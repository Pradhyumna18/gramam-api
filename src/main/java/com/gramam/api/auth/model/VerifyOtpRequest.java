package com.gramam.api.auth.model;

public record VerifyOtpRequest(String phone, String code) {
}
