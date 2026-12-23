package com.gramam.api.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import com.gramam.api.auth.config.AuthProperties;
import com.gramam.api.auth.exception.AuthErrorCode;
import com.gramam.api.auth.exception.AuthException;
import com.gramam.api.auth.model.OtpSendResponse;
import com.gramam.api.auth.sms.OtpSender;

/**
 * Creates and checks one-time codes. The rules live here, not in the app: a code is 6 random digits, valid for a
 * few minutes and usable once; a number gets a limited number of codes per hour with a pause between them; and
 * too many wrong tries lock the number for a while. Codes are never stored, only a keyed hash.
 *
 * <p>State is in memory (see {@link PhoneState}); it must move to a shared store before running several instances.
 */
@Service
public class OtpService {

	private static final Pattern PHONE = Pattern.compile("^[6-9]\\d{9}$");

	private static final Duration ONE_HOUR = Duration.ofHours(1);

	private static final int SWEEP_ABOVE = 10_000;

	private final AuthProperties properties;

	private final OtpSender sender;

	private final SecretKey key;

	private final Clock clock;

	private final SecureRandom random = new SecureRandom();

	private final Map<String, PhoneState> states = new ConcurrentHashMap<>();

	public OtpService(AuthProperties properties, OtpSender sender, SecretKey authSigningKey, Clock clock) {
		this.properties = properties;
		this.sender = sender;
		this.key = authSigningKey;
		this.clock = clock;
	}

	/** The valid form of a number: 10 digits, first digit 6 to 9. Throws {@code INVALID_PHONE} otherwise. */
	public static String requirePhone(String phone) {
		String trimmed = phone == null ? "" : phone.trim();
		if (!PHONE.matcher(trimmed).matches()) {
			throw AuthException.of(AuthErrorCode.INVALID_PHONE, "Enter a valid 10-digit mobile number.");
		}
		return trimmed;
	}

	public OtpSendResponse send(String rawPhone) {
		String phone = requirePhone(rawPhone);
		Instant now = clock.instant();
		sweepIfLarge(now);
		PhoneState state = states.computeIfAbsent(phone, p -> new PhoneState());

		synchronized (state) {
			if (state.isLocked(now)) {
				throw locked(state, now);
			}
			while (!state.sends.isEmpty() && !now.isBefore(state.sends.peekFirst().plus(ONE_HOUR))) {
				state.sends.pollFirst();
			}
			if (state.sends.size() >= properties.otpMaxSendsPerHour()) {
				throw tooManyRequests(state.sends.peekFirst().plus(ONE_HOUR), now);
			}
			Instant last = state.sends.peekLast();
			if (last != null && now.isBefore(last.plus(properties.otpResendAfter()))) {
				throw tooManyRequests(last.plus(properties.otpResendAfter()), now);
			}

			String code = String.format("%06d", random.nextInt(1_000_000));
			// If delivery fails nothing is recorded, so a failed send does not use up the user's limits.
			sender.send(phone, code);
			state.codeHash = hash(phone, code);
			state.expiresAt = now.plus(properties.otpTtl());
			state.wrongTries = 0;
			state.sends.addLast(now);
		}
		return new OtpSendResponse(properties.otpTtl().toSeconds(), properties.otpResendAfter().toSeconds());
	}

	/** Checks a code. Returns normally only when it is right; the code then stops working. */
	public void verify(String rawPhone, String code) {
		String phone = requirePhone(rawPhone);
		Instant now = clock.instant();
		PhoneState state = states.get(phone);
		if (state == null) {
			throw expired();
		}

		synchronized (state) {
			if (state.isLocked(now)) {
				throw locked(state, now);
			}
			if (state.codeHash == null || !now.isBefore(state.expiresAt)) {
				throw expired();
			}
			byte[] expected = state.codeHash;
			byte[] given = hash(phone, code == null ? "" : code.trim());
			if (!MessageDigest.isEqual(expected, given)) {
				state.wrongTries++;
				int left = properties.otpMaxWrongTries() - state.wrongTries;
				if (left <= 0) {
					state.lockedUntil = now.plus(properties.otpLockDuration());
					state.codeHash = null;
					state.wrongTries = 0;
					throw locked(state, now);
				}
				throw AuthException.incorrectCode(left);
			}
			state.codeHash = null;
			state.wrongTries = 0;
		}
	}

	private static AuthException expired() {
		return AuthException.of(AuthErrorCode.OTP_EXPIRED, "The code has expired. Ask for a new one.");
	}

	private AuthException locked(PhoneState state, Instant now) {
		return AuthException.waitFor(AuthErrorCode.LOCKED, "Too many wrong attempts. Try again later.",
				secondsUntil(state.lockedUntil, now));
	}

	private AuthException tooManyRequests(Instant until, Instant now) {
		return AuthException.waitFor(AuthErrorCode.TOO_MANY_REQUESTS, "Too many code requests. Try again later.",
				secondsUntil(until, now));
	}

	private static long secondsUntil(Instant until, Instant now) {
		return Math.max(1, (Duration.between(now, until).toMillis() + 999) / 1000);
	}

	/** Keyed hash bound to the number, so a code is only good for the number it was sent to. */
	private byte[] hash(String phone, String code) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(key);
			return mac.doFinal(("otp:" + phone + ":" + code).getBytes(StandardCharsets.UTF_8));
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException("HmacSHA256 is not available", e);
		}
	}

	/** Forgets numbers with nothing left to remember, so the map cannot grow without limit. */
	private void sweepIfLarge(Instant now) {
		if (states.size() > SWEEP_ABOVE) {
			states.entrySet().removeIf(entry -> entry.getValue().isIdle(now));
		}
	}

	/** What is remembered about one number. Always used inside {@code synchronized}. */
	private static final class PhoneState {

		byte[] codeHash;

		Instant expiresAt = Instant.EPOCH;

		int wrongTries;

		Instant lockedUntil = Instant.EPOCH;

		final Deque<Instant> sends = new ArrayDeque<>();

		boolean isLocked(Instant now) {
			return now.isBefore(lockedUntil);
		}

		synchronized boolean isIdle(Instant now) {
			return (codeHash == null || !now.isBefore(expiresAt)) && !isLocked(now)
					&& (sends.isEmpty() || !now.isBefore(sends.peekLast().plus(ONE_HOUR)));
		}
	}
}
