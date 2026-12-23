package com.gramam.api.auth.model;

/** A signed-in session: a short-lived access token, a one-time refresh token and the user's profile. */
public record SessionResponse(String accessToken, String refreshToken, ProfileResponse profile) {
}
