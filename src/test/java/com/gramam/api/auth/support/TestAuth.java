package com.gramam.api.auth.support;

import java.time.Duration;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.gramam.api.auth.config.AuthProperties;

/** Real settings and a fixed key, for tests that build the services by hand. */
public final class TestAuth {

	public static final SecretKey KEY = new SecretKeySpec("0123456789abcdef0123456789abcdef".getBytes(), "HmacSHA256");

	private TestAuth() {
	}

	/** The product defaults: 5 min code, 30 s resend, 5 per hour, 5 tries, 15 min lock, 15 min / 30 day tokens. */
	public static AuthProperties defaults() {
		return new AuthProperties(null, "gramam-api", Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofMinutes(5),
				Duration.ofSeconds(30), 5, 5, Duration.ofMinutes(15));
	}
}
