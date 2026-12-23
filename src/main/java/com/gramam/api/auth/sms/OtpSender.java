package com.gramam.api.auth.sms;

/**
 * Delivers a one-time code to a phone. The one place to plug in an SMS provider (MSG91, Twilio, ...): add an
 * implementation, activate it with a profile, and nothing else changes.
 */
public interface OtpSender {

	/**
	 * @param phone the 10-digit Indian mobile number
	 * @throws com.gramam.api.auth.exception.AuthException with {@code DELIVERY_FAILED} when the code could not be sent
	 */
	void send(String phone, String code);
}
