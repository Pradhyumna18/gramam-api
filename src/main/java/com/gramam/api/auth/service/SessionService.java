package com.gramam.api.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.gramam.api.auth.config.AuthProperties;
import com.gramam.api.auth.exception.AuthErrorCode;
import com.gramam.api.auth.exception.AuthException;
import com.gramam.api.auth.model.SessionResponse;
import com.gramam.api.auth.model.UserAccount;
import com.gramam.api.auth.repository.RefreshTokenRecord;
import com.gramam.api.auth.repository.RefreshTokenRepository;
import com.gramam.api.auth.repository.UserRepository;

/**
 * Sessions: an access token plus a refresh token that works once. Each refresh hands out a new refresh token and
 * retires the old one. If a retired token is presented again (it was copied, or the app lost the new one), the
 * whole chain is ended and the user signs in again: stealing a token never gives lasting access.
 */
@Service
public class SessionService {

	private final TokenService tokens;

	private final RefreshTokenRepository refreshTokens;

	private final UserRepository users;

	private final AuthProperties properties;

	private final Clock clock;

	private final SecureRandom random = new SecureRandom();

	public SessionService(TokenService tokens, RefreshTokenRepository refreshTokens, UserRepository users,
			AuthProperties properties, Clock clock) {
		this.tokens = tokens;
		this.refreshTokens = refreshTokens;
		this.users = users;
		this.properties = properties;
		this.clock = clock;
	}

	/** A new sign-in: starts a new chain of refresh tokens. */
	public SessionResponse start(UserAccount user) {
		return issue(user, UUID.randomUUID().toString());
	}

	/** Swaps a refresh token for a new session. Throws {@code SESSION_EXPIRED} for anything that is not a live, unused token. */
	public synchronized SessionResponse refresh(String refreshToken) {
		Optional<RefreshTokenRecord> found = lookup(refreshToken);
		if (found.isEmpty()) {
			throw ended();
		}
		RefreshTokenRecord record = found.get();
		if (record.used()) {
			refreshTokens.revokeFamily(record.familyId());
			throw ended();
		}
		if (!clock.instant().isBefore(record.expiresAt())) {
			refreshTokens.revokeFamily(record.familyId());
			throw ended();
		}
		UserAccount user = users.findById(record.userId()).orElseThrow(SessionService::ended);
		refreshTokens.markUsed(record.hash());
		return issue(user, record.familyId());
	}

	/** Ends the sign-in this token belongs to. Never fails: an unknown token is simply already gone. */
	public synchronized void end(String refreshToken) {
		lookup(refreshToken).ifPresent(record -> refreshTokens.revokeFamily(record.familyId()));
	}

	private SessionResponse issue(UserAccount user, String familyId) {
		String refreshToken = newRefreshToken();
		Instant expiresAt = clock.instant().plus(properties.refreshTokenTtl());
		refreshTokens.save(new RefreshTokenRecord(hash(refreshToken), user.id(), familyId, expiresAt, false));
		return new SessionResponse(tokens.createAccessToken(user.id()), refreshToken, user.toResponse());
	}

	private Optional<RefreshTokenRecord> lookup(String refreshToken) {
		if (refreshToken == null || refreshToken.isBlank()) {
			return Optional.empty();
		}
		return refreshTokens.findByHash(hash(refreshToken.trim()));
	}

	private static AuthException ended() {
		return AuthException.of(AuthErrorCode.SESSION_EXPIRED, "Your session has ended. Please sign in again.");
	}

	/** 256 random bits: unguessable, so a plain SHA-256 is enough to store it safely. */
	private String newRefreshToken() {
		byte[] bytes = new byte[32];
		random.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private static String hash(String token) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is not available", e);
		}
	}
}
