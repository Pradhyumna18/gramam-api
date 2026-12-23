package com.gramam.api.auth.exception;

/** An authentication failure with a machine-readable code and, where useful, how long to wait or how many tries are left. */
public class AuthException extends RuntimeException {

	private final AuthErrorCode code;

	private final Long retryAfterSeconds;

	private final Integer attemptsLeft;

	private AuthException(AuthErrorCode code, String message, Long retryAfterSeconds, Integer attemptsLeft) {
		super(message);
		this.code = code;
		this.retryAfterSeconds = retryAfterSeconds;
		this.attemptsLeft = attemptsLeft;
	}

	public static AuthException of(AuthErrorCode code, String message) {
		return new AuthException(code, message, null, null);
	}

	public static AuthException waitFor(AuthErrorCode code, String message, long retryAfterSeconds) {
		return new AuthException(code, message, retryAfterSeconds, null);
	}

	public static AuthException incorrectCode(int attemptsLeft) {
		return new AuthException(AuthErrorCode.OTP_INCORRECT, "The code is not correct.", null, attemptsLeft);
	}

	public AuthErrorCode code() {
		return code;
	}

	/** Seconds the client should wait before trying again, or {@code null}. */
	public Long retryAfterSeconds() {
		return retryAfterSeconds;
	}

	/** Wrong tries left before the number is locked, or {@code null}. */
	public Integer attemptsLeft() {
		return attemptsLeft;
	}
}
