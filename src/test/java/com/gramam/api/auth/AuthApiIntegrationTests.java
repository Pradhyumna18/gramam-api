package com.gramam.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.gramam.api.auth.sms.OtpSender;
import com.gramam.api.auth.support.CapturingOtpSender;
import com.gramam.api.auth.support.MutableClock;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** The whole sign-in flow over HTTP: real security, real tokens, a controllable clock and a captured SMS. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(AuthApiIntegrationTests.TestBeans.class)
class AuthApiIntegrationTests {

	@TestConfiguration
	static class TestBeans {

		@Bean
		@Primary
		MutableClock testClock() {
			return new MutableClock();
		}

		@Bean
		@Primary
		CapturingOtpSender capturingSender() {
			return new CapturingOtpSender();
		}
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper json;

	@Autowired
	private MutableClock clock;

	@Autowired
	private CapturingOtpSender sender;

	// Each test uses its own number, because the API keeps state in memory between tests.
	private static int counter = 0;

	private static String newPhone() {
		return "9" + String.format("%09d", 100_000_000 + (++counter));
	}

	private ResultActions postJson(String path, String body) throws Exception {
		return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private JsonNode body(ResultActions result) throws Exception {
		return json.readTree(result.andReturn().getResponse().getContentAsString());
	}

	private JsonNode signIn(String phone) throws Exception {
		postJson("/api/v1/auth/otp/send", "{\"phone\":\"" + phone + "\"}").andExpect(status().isOk());
		JsonNode session = body(postJson("/api/v1/auth/otp/verify",
				"{\"phone\":\"" + phone + "\",\"code\":\"" + sender.lastCodeFor(phone) + "\"}").andExpect(status().isOk()));
		clock.advance(Duration.ofSeconds(31));
		return session;
	}

	@Test
	void fullFlowFromFirstCodeToSignOut() throws Exception {
		String phone = newPhone();

		postJson("/api/v1/auth/otp/send", "{\"phone\":\"" + phone + "\"}").andExpect(status().isOk())
			.andExpect(jsonPath("$.expiresInSeconds").value(300))
			.andExpect(jsonPath("$.resendAfterSeconds").value(30));

		JsonNode session = body(postJson("/api/v1/auth/otp/verify",
				"{\"phone\":\"" + phone + "\",\"code\":\"" + sender.lastCodeFor(phone) + "\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.isNewUser").value(true))
			.andExpect(jsonPath("$.profile.phone").value(phone))
			.andExpect(jsonPath("$.profile.profileComplete").value(false))
			.andExpect(jsonPath("$.profile.name").doesNotExist()));
		String access = session.get("accessToken").asString();
		String refresh = session.get("refreshToken").asString();

		mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.phone").value(phone));

		mockMvc
			.perform(put("/api/v1/auth/profile").header("Authorization", "Bearer " + access)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Lakshmi Devi\",\"villageKey\":\"Pochampally|Yadadri Bhuvanagiri|Telangana\",\"language\":\"en\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.profileComplete").value(true))
			.andExpect(jsonPath("$.name").value("Lakshmi Devi"));

		JsonNode refreshed = body(postJson("/api/v1/auth/refresh", "{\"refreshToken\":\"" + refresh + "\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.profile.profileComplete").value(true)));
		assertThat(refreshed.get("refreshToken").asString()).isNotEqualTo(refresh);

		postJson("/api/v1/auth/logout", "{\"refreshToken\":\"" + refreshed.get("refreshToken").asString() + "\"}")
			.andExpect(status().isNoContent());
		postJson("/api/v1/auth/refresh", "{\"refreshToken\":\"" + refreshed.get("refreshToken").asString() + "\"}")
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("session_expired"));
	}

	@Test
	void aReturningUserComesBackWithTheirProfile() throws Exception {
		String phone = newPhone();
		String access = signIn(phone).get("accessToken").asString();
		mockMvc.perform(put("/api/v1/auth/profile").header("Authorization", "Bearer " + access)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Asha Reddy\",\"villageKey\":\"Malana|Kullu|Himachal Pradesh\",\"language\":\"te\"}"))
			.andExpect(status().isOk());

		postJson("/api/v1/auth/otp/send", "{\"phone\":\"" + phone + "\"}").andExpect(status().isOk());
		postJson("/api/v1/auth/otp/verify", "{\"phone\":\"" + phone + "\",\"code\":\"" + sender.lastCodeFor(phone) + "\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.isNewUser").value(false))
			.andExpect(jsonPath("$.profile.name").value("Asha Reddy"))
			.andExpect(jsonPath("$.profile.villageKey").value("Malana|Kullu|Himachal Pradesh"))
			.andExpect(jsonPath("$.profile.language").value("te"));
	}

	// ---- errors: the shape the app relies on -----------------------------------------------------

	@Test
	void anInvalidNumberIsA400WithACode() throws Exception {
		postJson("/api/v1/auth/otp/send", "{\"phone\":\"12345\"}").andExpect(status().isBadRequest())
			.andExpect(header().string("Content-Type", "application/problem+json"))
			.andExpect(jsonPath("$.code").value("invalid_phone"))
			.andExpect(jsonPath("$.status").value(400));
	}

	@Test
	void aWrongCodeSaysHowManyTriesAreLeft() throws Exception {
		String phone = newPhone();
		postJson("/api/v1/auth/otp/send", "{\"phone\":\"" + phone + "\"}");
		String code = sender.lastCodeFor(phone);
		String wrong = code.equals("000000") ? "111111" : "000000";

		postJson("/api/v1/auth/otp/verify", "{\"phone\":\"" + phone + "\",\"code\":\"" + wrong + "\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("otp_incorrect"))
			.andExpect(jsonPath("$.attemptsLeft").value(4));
	}

	@Test
	void lockingAndWaitingCarryRetryAfter() throws Exception {
		String phone = newPhone();
		postJson("/api/v1/auth/otp/send", "{\"phone\":\"" + phone + "\"}");
		String wrong = sender.lastCodeFor(phone).equals("000000") ? "111111" : "000000";

		postJson("/api/v1/auth/otp/send", "{\"phone\":\"" + phone + "\"}").andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("too_many_requests"))
			.andExpect(header().string("Retry-After", "30"))
			.andExpect(jsonPath("$.retryAfterSeconds").value(30));

		for (int i = 0; i < 4; i++) {
			postJson("/api/v1/auth/otp/verify", "{\"phone\":\"" + phone + "\",\"code\":\"" + wrong + "\"}")
				.andExpect(jsonPath("$.code").value("otp_incorrect"));
		}
		postJson("/api/v1/auth/otp/verify", "{\"phone\":\"" + phone + "\",\"code\":\"" + wrong + "\"}")
			.andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("locked"))
			.andExpect(jsonPath("$.retryAfterSeconds").value(900))
			.andExpect(header().string("Retry-After", "900"));
	}

	@Test
	void anUndeliverableCodeIsA502WithACode() throws Exception {
		String phone = newPhone();
		sender.failNextSends(true);
		try {
			postJson("/api/v1/auth/otp/send", "{\"phone\":\"" + phone + "\"}").andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.code").value("delivery_failed"));
		}
		finally {
			sender.failNextSends(false);
		}
	}

	@Test
	void theProfileCanOnlyBeCompletedOnce() throws Exception {
		String access = signIn(newPhone()).get("accessToken").asString();
		String profile = "{\"name\":\"Asha Reddy\",\"villageKey\":\"Malana|Kullu|Himachal Pradesh\",\"language\":\"en\"}";

		mockMvc.perform(put("/api/v1/auth/profile").header("Authorization", "Bearer " + access)
			.contentType(MediaType.APPLICATION_JSON).content(profile)).andExpect(status().isOk());
		mockMvc.perform(put("/api/v1/auth/profile").header("Authorization", "Bearer " + access)
			.contentType(MediaType.APPLICATION_JSON).content(profile))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("duplicate"));
	}

	@Test
	void anInvalidProfileIsA400WithACode() throws Exception {
		String access = signIn(newPhone()).get("accessToken").asString();

		mockMvc.perform(put("/api/v1/auth/profile").header("Authorization", "Bearer " + access)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"X\",\"villageKey\":\"a|b|c\",\"language\":\"en\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("invalid_profile"));
	}

	// ---- protection ----------------------------------------------------------------------------

	@Test
	void protectedEndpointsNeedAToken() throws Exception {
		mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("session_expired"));
		mockMvc.perform(put("/api/v1/auth/profile").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("session_expired"));
	}

	@Test
	void aGarbageTokenIsAnEndedSession() throws Exception {
		mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer not.a.token"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("session_expired"));
	}

	@Test
	void anExpiredAccessTokenSaysTokenExpiredSoTheAppCanRefresh() throws Exception {
		JsonNode session = signIn(newPhone());
		String access = session.get("accessToken").asString();

		clock.advance(Duration.ofMinutes(15));

		mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("token_expired"));

		String fresh = body(postJson("/api/v1/auth/refresh", "{\"refreshToken\":\"" + session.get("refreshToken").asString() + "\"}")
			.andExpect(status().isOk())).get("accessToken").asString();
		mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + fresh)).andExpect(status().isOk());
	}

	@Test
	void anAccessTokenStillWorksJustBeforeItExpires() throws Exception {
		String access = signIn(newPhone()).get("accessToken").asString();

		clock.advance(Duration.ofMinutes(14));

		mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access)).andExpect(status().isOk());
	}

	@Test
	void theRefreshTokenCannotBeUsedAsAnAccessToken() throws Exception {
		String refresh = signIn(newPhone()).get("refreshToken").asString();

		mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + refresh))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void unknownPathsAreProtectedByDefault() throws Exception {
		mockMvc.perform(get("/api/v1/anything-new")).andExpect(status().isUnauthorized());
	}

	@Test
	void schemesAndHealthStayPublic() throws Exception {
		mockMvc.perform(get("/api/v1/schemes")).andExpect(status().isOk());
		mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
	}

	@Test
	void theDevProfileAllowsTheLocalWebBuildToCallTheApi() throws Exception {
		mockMvc.perform(options("/api/v1/auth/otp/send").header("Origin", "http://localhost:3411")
			.header("Access-Control-Request-Method", "POST")
			.header("Access-Control-Request-Headers", "content-type"))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3411"));

		mockMvc.perform(options("/api/v1/auth/otp/send").header("Origin", "https://evil.example")
			.header("Access-Control-Request-Method", "POST"))
			.andExpect(status().isForbidden());
	}

	@Test
	void theCodeIsNeverPartOfAnyResponse() throws Exception {
		String phone = newPhone();

		String sent = postJson("/api/v1/auth/otp/send", "{\"phone\":\"" + phone + "\"}").andReturn().getResponse().getContentAsString();

		assertThat(sent).doesNotContain(sender.lastCodeFor(phone));
	}
}
