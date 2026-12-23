package com.gramam.api.auth.model;

/** A person who signed in with a mobile number. Profile fields are {@code null} until the profile is completed. */
public record UserAccount(String id, String phone, String name, String villageKey, String language,
		boolean profileComplete) {

	public static UserAccount newUser(String id, String phone) {
		return new UserAccount(id, phone, null, null, null, false);
	}

	public UserAccount withProfile(String name, String villageKey, String language) {
		return new UserAccount(id, phone, name, villageKey, language, true);
	}

	public ProfileResponse toResponse() {
		return new ProfileResponse(id, phone, name, villageKey, language, profileComplete);
	}
}
