package com.gramam.api.auth.repository;

import java.util.Optional;

import com.gramam.api.auth.model.UserAccount;

/** Where users live. In memory today; replace the implementation (one account per phone number) to use a database. */
public interface UserRepository {

	Optional<UserAccount> findById(String id);

	/** Returns the account of this number, creating it (atomically) when there is none. */
	Lookup findOrCreateByPhone(String phone);

	UserAccount save(UserAccount user);

	record Lookup(UserAccount user, boolean created) {
	}
}
