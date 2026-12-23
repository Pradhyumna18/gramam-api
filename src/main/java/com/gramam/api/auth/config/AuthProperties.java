package com.gramam.api.auth.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings under {@code gramam.auth}. The defaults are the product rules: a code lives 5 minutes and works
 * once, 5 wrong tries lock the number for 15 minutes, a new code may be asked for after 30 seconds and at
 * most 5 times an hour, an access token lives 15 minutes and a refresh token 30 days.
 *
 * @param secret key for signing access tokens and hashing codes (at least 32 characters). When empty, a random
 * key is created at startup (every restart then ends all sessions, which is what the in-memory stores do anyway).
 * Set it with the {@code GRAMAM_AUTH_SECRET} environment variable, never in a file.
 */
@ConfigurationProperties("gramam.auth")
public record AuthProperties(String secret, @DefaultValue("gramam-api") String issuer,
		@DefaultValue("15m") Duration accessTokenTtl, @DefaultValue("30d") Duration refreshTokenTtl,
		@DefaultValue("5m") Duration otpTtl, @DefaultValue("30s") Duration otpResendAfter,
		@DefaultValue("5") int otpMaxSendsPerHour, @DefaultValue("5") int otpMaxWrongTries,
		@DefaultValue("15m") Duration otpLockDuration) {
}
