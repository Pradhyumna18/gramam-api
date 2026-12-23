package com.gramam.api.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.gramam.api.auth.config.AuthProperties;
import com.gramam.api.auth.exception.AuthErrorCode;
import com.gramam.api.auth.exception.AuthException;
import com.gramam.api.auth.model.ProfileRequest;
import com.gramam.api.auth.model.SessionResponse;
import com.gramam.api.auth.model.VerifyResponse;
import com.gramam.api.auth.repository.InMemoryRefreshTokenRepository;
import com.gramam.api.auth.repository.InMemoryUserRepository;
import com.gramam.api.auth.support.CapturingOtpSender;
import com.gramam.api.auth.support.MutableClock;
import com.gramam.api.auth.support.TestAuth;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

class AuthServiceTests {

	private static final String PHONE = "9876543210";

	private static final String VILLAGE = "Pochampally|Yadadri Bhuvanagiri|Telangana";

	private MutableClock clock;

	private CapturingOtpSender sender;

	private AuthService auth;

	private JwtDecoder decoder;

	@BeforeEach
	void setUp() {
		clock = new MutableClock();
		sender = new CapturingOtpSender();
		AuthProperties properties = TestAuth.defaults();
		InMemoryUserRepository users = new InMemoryUserRepository();
		TokenService tokens = new TokenService(new NimbusJwtEncoder(new ImmutableSecret<>(TestAuth.KEY)), properties, clock);
		SessionService sessions = new SessionService(tokens, new InMemoryRefreshTokenRepository(clock), users, properties,
				clock);
		auth = new AuthService(new OtpService(properties, sender, TestAuth.KEY, clock), sessions, users);
		decoder = NimbusJwtDecoder.withSecretKey(TestAuth.KEY).macAlgorithm(MacAlgorithm.HS256).build();
	}

	private VerifyResponse signIn(String phone) {
		auth.sendOtp(phone);
		VerifyResponse response = auth.verifyOtp(phone, sender.lastCodeFor(phone));
		clock.advance(Duration.ofSeconds(31));
		return response;
	}

	private static AuthException thrownBy(Runnable call) {
		try {
			call.run();
		}
		catch (AuthException e) {
			return e;
		}
		throw new AssertionError("Expected an AuthException");
	}

	private static ProfileRequest profile(String name, String village, String language) {
		return new ProfileRequest(name, village, language);
	}

	// ---- signing in ----------------------------------------------------------------------------

	@Test
	void aNewNumberGetsAnAccountWithAnIncompleteProfile() {
		VerifyResponse response = signIn(PHONE);

		assertThat(response.isNewUser()).isTrue();
		assertThat(response.profile().phone()).isEqualTo(PHONE);
		assertThat(response.profile().profileComplete()).isFalse();
		assertThat(response.profile().name()).isNull();
		assertThat(response.accessToken()).isNotBlank();
		assertThat(response.refreshToken()).isNotBlank();
	}

	@Test
	void theSameNumberNeverGetsASecondAccount() {
		VerifyResponse first = signIn(PHONE);
		VerifyResponse second = signIn(PHONE);

		assertThat(second.isNewUser()).isFalse();
		assertThat(second.profile().id()).isEqualTo(first.profile().id());
	}

	@Test
	void differentNumbersGetDifferentAccounts() {
		assertThat(signIn(PHONE).profile().id()).isNotEqualTo(signIn("9876543211").profile().id());
	}

	@Test
	void aWrongCodeDoesNotSignAnyoneIn() {
		auth.sendOtp(PHONE);
		String wrong = sender.lastCodeFor(PHONE).equals("000000") ? "111111" : "000000";

		assertThat(thrownBy(() -> auth.verifyOtp(PHONE, wrong)).code()).isEqualTo(AuthErrorCode.OTP_INCORRECT);
	}

	@Test
	void theAccessTokenHoldsOnlyTheUserIdAndLastsFifteenMinutes() {
		VerifyResponse response = signIn(PHONE);

		var jwt = decoder.decode(response.accessToken());
		assertThat(jwt.getSubject()).isEqualTo(response.profile().id());
		assertThat(jwt.getClaimAsString("iss")).isEqualTo("gramam-api");
		assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
		assertThat(jwt.getClaims().keySet()).doesNotContain("phone", "name");
	}

	// ---- the profile ---------------------------------------------------------------------------

	@Test
	void completesTheProfileOnce() {
		String id = signIn(PHONE).profile().id();

		var saved = auth.completeProfile(id, profile("  Lakshmi Devi ", VILLAGE, "en"));

		assertThat(saved.name()).isEqualTo("Lakshmi Devi");
		assertThat(saved.villageKey()).isEqualTo(VILLAGE);
		assertThat(saved.language()).isEqualTo("en");
		assertThat(saved.profileComplete()).isTrue();
		assertThat(auth.profile(id)).isEqualTo(saved);

		assertThat(thrownBy(() -> auth.completeProfile(id, profile("Other Name", VILLAGE, "en"))).code())
			.isEqualTo(AuthErrorCode.DUPLICATE);
	}

	@Test
	void aReturningUserGetsTheirSavedProfile() {
		String id = signIn(PHONE).profile().id();
		auth.completeProfile(id, profile("Lakshmi Devi", VILLAGE, "te"));

		VerifyResponse again = signIn(PHONE);

		assertThat(again.isNewUser()).isFalse();
		assertThat(again.profile().profileComplete()).isTrue();
		assertThat(again.profile().name()).isEqualTo("Lakshmi Devi");
		assertThat(again.profile().language()).isEqualTo("te");
	}

	@Test
	void acceptsNamesInAnyScriptAndCommonPunctuation() {
		for (String name : new String[] { "Asha Reddy", "K. Ramesh", "D'Souza", "Mary-Anne", "రవి కుమార్", "आशा रेड्डी" }) {
			String id = signIn("9" + String.format("%09d", Math.abs(name.hashCode()) % 1_000_000_000)).profile().id();
			assertThat(auth.completeProfile(id, profile(name, VILLAGE, "en")).name()).isEqualTo(name);
		}
	}

	@Test
	void refusesInvalidProfiles() {
		String id = signIn(PHONE).profile().id();
		String longName = "x".repeat(61);

		for (ProfileRequest bad : new ProfileRequest[] { profile(null, VILLAGE, "en"), profile("A", VILLAGE, "en"),
				profile("R2D2", VILLAGE, "en"), profile("<b>Hi</b>", VILLAGE, "en"), profile(longName, VILLAGE, "en"),
				profile("Lakshmi", null, "en"), profile("Lakshmi", "Pochampally", "en"),
				profile("Lakshmi", "A||C", "en"), profile("Lakshmi", "a|b|c|d", "en"),
				profile("Lakshmi", "x".repeat(201), "en"), profile("Lakshmi", VILLAGE, null),
				profile("Lakshmi", VILLAGE, "hi"), profile("Lakshmi", VILLAGE, "EN") }) {
			assertThat(thrownBy(() -> auth.completeProfile(id, bad)).code()).as(bad.toString())
				.isEqualTo(AuthErrorCode.INVALID_PROFILE);
		}
		assertThat(auth.profile(id).profileComplete()).isFalse();
	}

	@Test
	void aValidTokenForAnUnknownUserCountsAsAnEndedSession() {
		assertThat(thrownBy(() -> auth.profile("nobody")).code()).isEqualTo(AuthErrorCode.SESSION_EXPIRED);
		assertThat(thrownBy(() -> auth.completeProfile("nobody", profile("Lakshmi", VILLAGE, "en"))).code())
			.isEqualTo(AuthErrorCode.SESSION_EXPIRED);
	}

	// ---- refresh tokens ------------------------------------------------------------------------

	@Test
	void refreshingGivesANewSessionForTheSameUser() {
		VerifyResponse first = signIn(PHONE);

		SessionResponse second = auth.refresh(first.refreshToken());

		assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
		assertThat(second.accessToken()).isNotEqualTo(first.accessToken());
		assertThat(second.profile().id()).isEqualTo(first.profile().id());
	}

	@Test
	void aRefreshTokenWorksOnceAndReplayingItEndsTheWholeChain() {
		VerifyResponse first = signIn(PHONE);
		SessionResponse second = auth.refresh(first.refreshToken());

		assertThat(thrownBy(() -> auth.refresh(first.refreshToken())).code()).isEqualTo(AuthErrorCode.SESSION_EXPIRED);
		// The replay is treated as theft: the newer token of the same chain stops working too.
		assertThat(thrownBy(() -> auth.refresh(second.refreshToken())).code()).isEqualTo(AuthErrorCode.SESSION_EXPIRED);
	}

	@Test
	void aReplayDoesNotEndTheUsersOtherSignIns() {
		VerifyResponse phone = signIn(PHONE);
		VerifyResponse tablet = signIn(PHONE);
		auth.refresh(phone.refreshToken());
		assertThat(thrownBy(() -> auth.refresh(phone.refreshToken())).code()).isEqualTo(AuthErrorCode.SESSION_EXPIRED);

		assertThat(auth.refresh(tablet.refreshToken()).profile().id()).isEqualTo(tablet.profile().id());
	}

	@Test
	void refreshTokensLastThirtyDays() {
		VerifyResponse first = signIn(PHONE);

		clock.advance(Duration.ofDays(29));
		SessionResponse second = auth.refresh(first.refreshToken());

		clock.advance(Duration.ofDays(30));
		assertThat(thrownBy(() -> auth.refresh(second.refreshToken())).code()).isEqualTo(AuthErrorCode.SESSION_EXPIRED);
	}

	@Test
	void unknownOrEmptyRefreshTokensAreAnEndedSession() {
		for (String token : new String[] { null, "", "  ", "not-a-token" }) {
			assertThat(thrownBy(() -> auth.refresh(token)).code()).as(String.valueOf(token))
				.isEqualTo(AuthErrorCode.SESSION_EXPIRED);
		}
	}

	@Test
	void logoutMakesTheRefreshTokenUselessAndNeverFails() {
		VerifyResponse first = signIn(PHONE);
		SessionResponse second = auth.refresh(first.refreshToken());

		auth.logout(second.refreshToken());

		assertThat(thrownBy(() -> auth.refresh(second.refreshToken())).code()).isEqualTo(AuthErrorCode.SESSION_EXPIRED);
		auth.logout(second.refreshToken());
		auth.logout(null);
		auth.logout("garbage");
	}

	@Test
	void logoutEndsOnlyThatSignIn() {
		VerifyResponse phone = signIn(PHONE);
		VerifyResponse tablet = signIn(PHONE);

		auth.logout(phone.refreshToken());

		assertThat(auth.refresh(tablet.refreshToken()).profile().id()).isEqualTo(tablet.profile().id());
	}
}
