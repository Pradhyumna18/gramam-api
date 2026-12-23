package com.gramam.api.auth.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** A session plus whether this verification created the account. */
public record VerifyResponse(String accessToken, String refreshToken, ProfileResponse profile,
		@JsonProperty("isNewUser") boolean isNewUser) {
}
