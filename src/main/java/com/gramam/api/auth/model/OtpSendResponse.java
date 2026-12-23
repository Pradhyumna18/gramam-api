package com.gramam.api.auth.model;

public record OtpSendResponse(long expiresInSeconds, long resendAfterSeconds) {
}
