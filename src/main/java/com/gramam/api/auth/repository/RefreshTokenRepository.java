package com.gramam.api.auth.repository;

import java.util.Optional;

/** Where refresh tokens live (as hashes). In memory today. */
public interface RefreshTokenRepository {

	void save(RefreshTokenRecord record);

	Optional<RefreshTokenRecord> findByHash(String hash);

	void markUsed(String hash);

	/** Deletes every token of the sign-in chain, used or not. */
	void revokeFamily(String familyId);
}
