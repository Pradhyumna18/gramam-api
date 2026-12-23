package com.gramam.api.auth.repository;

import java.time.Instant;

/**
 * A refresh token as stored: only its hash is kept. All tokens handed out from one sign-in share a {@code familyId},
 * so a stolen token that is replayed can end the whole chain.
 */
public record RefreshTokenRecord(String hash, String userId, String familyId, Instant expiresAt, boolean used) {

	public RefreshTokenRecord markUsed() {
		return new RefreshTokenRecord(hash, userId, familyId, expiresAt, true);
	}
}
