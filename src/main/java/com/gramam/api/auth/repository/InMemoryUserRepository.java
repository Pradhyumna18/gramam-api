package com.gramam.api.auth.repository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

import com.gramam.api.auth.model.UserAccount;

@Repository
public class InMemoryUserRepository implements UserRepository {

	private final Map<String, UserAccount> byId = new ConcurrentHashMap<>();

	private final Map<String, String> idByPhone = new ConcurrentHashMap<>();

	@Override
	public Optional<UserAccount> findById(String id) {
		return Optional.ofNullable(byId.get(id));
	}

	@Override
	public Lookup findOrCreateByPhone(String phone) {
		boolean[] created = { false };
		String id = idByPhone.computeIfAbsent(phone, p -> {
			UserAccount user = UserAccount.newUser(UUID.randomUUID().toString(), p);
			byId.put(user.id(), user);
			created[0] = true;
			return user.id();
		});
		return new Lookup(byId.get(id), created[0]);
	}

	@Override
	public UserAccount save(UserAccount user) {
		byId.put(user.id(), user);
		return user;
	}
}
