package com.gramam.api.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.gramam.api.auth.exception.AuthErrorCode;
import com.gramam.api.auth.exception.AuthException;
import com.gramam.api.auth.model.OtpSendResponse;
import com.gramam.api.auth.support.CapturingOtpSender;
import com.gramam.api.auth.support.MutableClock;
import com.gramam.api.auth.support.TestAuth;

class OtpServiceTests {

	private static final String PHONE = "9876543210";

	private MutableClock clock;

	private CapturingOtpSender sender;

	private OtpService otp;

	@BeforeEach
	void setUp() {
		clock = new MutableClock();
		sender = new CapturingOtpSender();
		otp = new OtpService(TestAuth.defaults(), sender, TestAuth.KEY, clock);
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

	@Test
	void sendsASixDigitCodeValidForFiveMinutesAndAllowsAnotherAfterThirtySeconds() {
		OtpSendResponse response = otp.send(PHONE);

		assertThat(response).isEqualTo(new OtpSendResponse(300, 30));
		assertThat(sender.lastCodeFor(PHONE)).matches("\\d{6}");
	}

	@Test
	void rejectsNumbersThatAreNotIndianMobileNumbers() {
		for (String bad : new String[] { null, "", "12345", "5123456789", "98765432100", "98765abcde", "+919876543210" }) {
			assertThat(thrownBy(() -> otp.send(bad)).code()).as(String.valueOf(bad)).isEqualTo(AuthErrorCode.INVALID_PHONE);
		}
		assertThat(sender.all()).isEmpty();
	}

	@Test
	void acceptsSurroundingSpaces() {
		otp.send(" " + PHONE + " ");

		assertThat(sender.all()).hasSize(1);
		assertThat(sender.all().get(0).phone()).isEqualTo(PHONE);
	}

	@Test
	void makesTheUserWaitThirtySecondsBetweenCodes() {
		otp.send(PHONE);
		clock.advance(Duration.ofSeconds(10));

		AuthException early = thrownBy(() -> otp.send(PHONE));
		assertThat(early.code()).isEqualTo(AuthErrorCode.TOO_MANY_REQUESTS);
		assertThat(early.retryAfterSeconds()).isEqualTo(20);

		clock.advance(Duration.ofSeconds(20));
		otp.send(PHONE);
		assertThat(sender.all()).hasSize(2);
	}

	@Test
	void allowsFiveCodesAnHourThenAsksToWait() {
		for (int i = 0; i < 5; i++) {
			otp.send(PHONE);
			clock.advance(Duration.ofSeconds(31));
		}

		AuthException sixth = thrownBy(() -> otp.send(PHONE));
		assertThat(sixth.code()).isEqualTo(AuthErrorCode.TOO_MANY_REQUESTS);
		// The first code was sent 155 s ago, so the window frees up in 3600 - 155 = 3445 s.
		assertThat(sixth.retryAfterSeconds()).isEqualTo(3445);

		clock.advance(Duration.ofHours(1));
		otp.send(PHONE);
	}

	@Test
	void limitsAreKeptPerNumber() {
		otp.send(PHONE);

		otp.send("9876543211");

		assertThat(sender.all()).hasSize(2);
	}

	@Test
	void aFailedDeliveryDoesNotUseUpTheUsersLimits() {
		sender.failNextSends(true);
		assertThat(thrownBy(() -> otp.send(PHONE)).code()).isEqualTo(AuthErrorCode.DELIVERY_FAILED);

		sender.failNextSends(false);
		otp.send(PHONE);

		assertThat(sender.all()).hasSize(1);
	}

	@Test
	void theRightCodeIsAcceptedOnce() {
		otp.send(PHONE);
		String code = sender.lastCodeFor(PHONE);

		otp.verify(PHONE, code);

		assertThat(thrownBy(() -> otp.verify(PHONE, code)).code()).isEqualTo(AuthErrorCode.OTP_EXPIRED);
	}

	@Test
	void saysHowManyTriesAreLeftAfterAWrongCode() {
		otp.send(PHONE);

		AuthException first = thrownBy(() -> otp.verify(PHONE, wrong()));

		assertThat(first.code()).isEqualTo(AuthErrorCode.OTP_INCORRECT);
		assertThat(first.attemptsLeft()).isEqualTo(4);
	}

	private String wrong() {
		return sender.lastCodeFor(PHONE).equals("000000") ? "111111" : "000000";
	}

	@Test
	void locksTheNumberForFifteenMinutesAfterFiveWrongCodesEvenForTheRightCode() {
		otp.send(PHONE);
		String right = sender.lastCodeFor(PHONE);
		for (int i = 0; i < 4; i++) {
			assertThat(thrownBy(() -> otp.verify(PHONE, wrong())).code()).isEqualTo(AuthErrorCode.OTP_INCORRECT);
		}

		AuthException fifth = thrownBy(() -> otp.verify(PHONE, wrong()));
		assertThat(fifth.code()).isEqualTo(AuthErrorCode.LOCKED);
		assertThat(fifth.retryAfterSeconds()).isEqualTo(900);

		clock.advance(Duration.ofMinutes(1));
		AuthException stillLocked = thrownBy(() -> otp.verify(PHONE, right));
		assertThat(stillLocked.code()).isEqualTo(AuthErrorCode.LOCKED);
		assertThat(stillLocked.retryAfterSeconds()).isEqualTo(840);
		assertThat(thrownBy(() -> otp.send(PHONE)).code()).isEqualTo(AuthErrorCode.LOCKED);

		clock.advance(Duration.ofMinutes(15));
		otp.send(PHONE);
		otp.verify(PHONE, sender.lastCodeFor(PHONE));
	}

	@Test
	void theLockedCodeCanNeverBeUsedAfterTheLockEnds() {
		otp.send(PHONE);
		String old = sender.lastCodeFor(PHONE);
		for (int i = 0; i < 5; i++) {
			thrownBy(() -> otp.verify(PHONE, wrong()));
		}
		clock.advance(Duration.ofMinutes(16));

		assertThat(thrownBy(() -> otp.verify(PHONE, old)).code()).isEqualTo(AuthErrorCode.OTP_EXPIRED);
	}

	@Test
	void aCodeStopsWorkingAfterFiveMinutes() {
		otp.send(PHONE);
		String code = sender.lastCodeFor(PHONE);

		clock.advance(Duration.ofMinutes(5));

		assertThat(thrownBy(() -> otp.verify(PHONE, code)).code()).isEqualTo(AuthErrorCode.OTP_EXPIRED);
	}

	@Test
	void aCodeStillWorksJustBeforeItExpires() {
		otp.send(PHONE);
		String code = sender.lastCodeFor(PHONE);

		clock.advance(Duration.ofMinutes(5).minusSeconds(1));

		otp.verify(PHONE, code);
	}

	@Test
	void aCodeThatWasNeverRequestedIsExpired() {
		assertThat(thrownBy(() -> otp.verify(PHONE, "123456")).code()).isEqualTo(AuthErrorCode.OTP_EXPIRED);
	}

	@Test
	void aNewCodeReplacesTheOldOneAndResetsTheWrongTries() {
		otp.send(PHONE);
		String first = sender.lastCodeFor(PHONE);
		thrownBy(() -> otp.verify(PHONE, wrong()));
		clock.advance(Duration.ofSeconds(31));
		otp.send(PHONE);
		String second = sender.lastCodeFor(PHONE);

		if (!first.equals(second)) {
			assertThat(thrownBy(() -> otp.verify(PHONE, first)).attemptsLeft()).isEqualTo(4);
		}
		otp.verify(PHONE, second);
	}

	@Test
	void aCodeOnlyWorksForTheNumberItWasSentTo() {
		otp.send(PHONE);
		String code = sender.lastCodeFor(PHONE);

		assertThat(thrownBy(() -> otp.verify("9876543211", code)).code()).isEqualTo(AuthErrorCode.OTP_EXPIRED);
	}

	@Test
	void malformedCodesAreWrongCodes() {
		otp.send(PHONE);

		assertThat(thrownBy(() -> otp.verify(PHONE, null)).code()).isEqualTo(AuthErrorCode.OTP_INCORRECT);
		assertThat(thrownBy(() -> otp.verify(PHONE, "12")).code()).isEqualTo(AuthErrorCode.OTP_INCORRECT);
		assertThat(thrownBy(() -> otp.verify(PHONE, "abcdef")).code()).isEqualTo(AuthErrorCode.OTP_INCORRECT);
	}

	@Test
	void codesAreSixDigitsAndVary() {
		java.util.Set<String> codes = new java.util.HashSet<>();
		for (int i = 0; i < 30; i++) {
			String phone = "98765" + String.format("%05d", i);
			otp.send(phone);
			codes.add(sender.lastCodeFor(phone));
		}

		assertThat(codes).allMatch(c -> c.matches("\\d{6}"));
		assertThat(codes.size()).isGreaterThan(20);
	}
}
