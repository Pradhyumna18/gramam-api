package com.gramam.api.auth.sms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.gramam.api.auth.exception.AuthErrorCode;
import com.gramam.api.auth.exception.AuthException;

/**
 * Used when no SMS provider is set up and the {@code dev} profile is off: it refuses to send, so nobody is told
 * a code was sent when it was not. Replace it with a real provider.
 */
@Component
@Profile("!dev")
public class UnconfiguredOtpSender implements OtpSender {

	private static final Logger log = LoggerFactory.getLogger(UnconfiguredOtpSender.class);

	@Override
	public void send(String phone, String code) {
		log.error("No SMS provider is configured, so no code was sent. Run with the 'dev' profile to print codes "
				+ "in this console, or add an OtpSender for a real provider.");
		throw AuthException.of(AuthErrorCode.DELIVERY_FAILED, "The code could not be sent.");
	}
}
