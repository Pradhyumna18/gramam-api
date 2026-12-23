package com.gramam.api.auth.model;

/** What the API tells a client about a user. */
public record ProfileResponse(String id, String phone, String name, String villageKey, String language,
		boolean profileComplete) {
}
