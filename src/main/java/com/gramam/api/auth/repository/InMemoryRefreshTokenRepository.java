package com.gramam.api.auth.repository;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

@Repository
public class InMemoryRefreshTokenRepository implements RefreshTokenRepository {

	private static final int PURGE_ABOVE = 10_000;

	private final Map<String, RefreshTokenRecord> byHash = new ConcurrentHashMap<>();

	private final Clock clock;

	public InMemoryRefreshTokenRepository(Clock clock) {
		this.clock = clock;
	}

	@Override
	public void save(RefreshTokenRecord record) {
		if (byHash.size() > PURGE_ABOVE) {
			Instant now = clock.instant();
			byHash.values().removeIf(r -> !now.isBefore(r.expiresAt()));
		}
		byHash.put(record.hash(), record);
	}

	@Override
	public Optional<RefreshTokenRecord> findByHash(String hash) {
		return Optional.ofNullable(byHash.get(hash));
	}

	@Override
	public void markUsed(String hash) {
		byHash.computeIfPresent(hash, (h, record) -> record.markUsed());
	}

	@Override
	public void revokeFamily(String familyId) {
		byHash.values().removeIf(r -> r.familyId().equals(familyId));
	}
}
