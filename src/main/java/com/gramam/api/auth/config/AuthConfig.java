package com.gramam.api.auth.config;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

/** Clock, signing key and JWT encoder/decoder. */
@Configuration
@EnableConfigurationProperties({ AuthProperties.class, CorsProperties.class })
public class AuthConfig {

	private static final Logger log = LoggerFactory.getLogger(AuthConfig.class);

	private static final int MIN_SECRET_LENGTH = 32;

	/** One clock for everything that depends on time, so tests can move it. */
	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

	@Bean
	SecretKey authSigningKey(AuthProperties properties) {
		byte[] bytes;
		String secret = properties.secret();
		if (secret == null || secret.isBlank()) {
			log.warn("GRAMAM_AUTH_SECRET is not set: using a random key. Every restart ends all sessions.");
			bytes = new byte[32];
			new SecureRandom().nextBytes(bytes);
		}
		else {
			bytes = secret.getBytes(StandardCharsets.UTF_8);
			if (bytes.length < MIN_SECRET_LENGTH) {
				throw new IllegalStateException(
						"gramam.auth.secret must be at least " + MIN_SECRET_LENGTH + " characters");
			}
		}
		return new SecretKeySpec(bytes, "HmacSHA256");
	}

	@Bean
	JwtEncoder jwtEncoder(SecretKey authSigningKey) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(authSigningKey));
	}

	/** Checks the signature, the issuer and the expiry exactly (no clock skew), using the shared clock. */
	@Bean
	JwtDecoder jwtDecoder(SecretKey authSigningKey, AuthProperties properties, Clock clock) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(authSigningKey).macAlgorithm(MacAlgorithm.HS256)
			.build();
		JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ZERO);
		timestamps.setClock(clock);
		decoder.setJwtValidator(
				new DelegatingOAuth2TokenValidator<>(timestamps, new JwtIssuerValidator(properties.issuer())));
		return decoder;
	}
}
