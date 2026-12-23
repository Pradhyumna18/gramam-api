package com.gramam.api.auth.exception;

import org.springframework.http.HttpStatus;

/**
 * Why an authentication call failed. {@link #wire()} is the stable value clients switch on (the
 * {@code code} member of the problem detail); the HTTP status is only a hint for generic clients.
 */
public enum AuthErrorCode {

	INVALID_PHONE(HttpStatus.BAD_REQUEST, "Invalid mobile number"),
	OTP_INCORRECT(HttpStatus.BAD_REQUEST, "Incorrect code"),
	OTP_EXPIRED(HttpStatus.BAD_REQUEST, "Code expired"),
	TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "Too many requests"),
	LOCKED(HttpStatus.TOO_MANY_REQUESTS, "Too many wrong attempts"),
	DELIVERY_FAILED(HttpStatus.BAD_GATEWAY, "Code could not be sent"),
	TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "Access token expired"),
	SESSION_EXPIRED(HttpStatus.UNAUTHORIZED, "Session ended"),
	DUPLICATE(HttpStatus.CONFLICT, "Profile already complete"),
	INVALID_PROFILE(HttpStatus.BAD_REQUEST, "Invalid profile");

	private final HttpStatus status;

	private final String title;

	AuthErrorCode(HttpStatus status, String title) {
		this.status = status;
		this.title = title;
	}

	public HttpStatus status() {
		return status;
	}

	public String title() {
		return title;
	}

	/** The lower-case value sent to clients, for example {@code otp_incorrect}. */
	public String wire() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}
}
