package com.gramam.api.auth.sms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Development only: prints the code in the API's console instead of sending an SMS. Active only with the
 * {@code dev} profile, so a production run can never write codes to its logs.
 */
@Component
@Profile("dev")
public class LoggingOtpSender implements OtpSender {

	private static final Logger log = LoggerFactory.getLogger(LoggingOtpSender.class);

	@Override
	public void send(String phone, String code) {
		log.info("[DEV SMS] Code for +91{}: {}", phone, code);
	}
}
