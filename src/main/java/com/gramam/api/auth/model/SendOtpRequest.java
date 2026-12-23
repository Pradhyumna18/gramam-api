package com.gramam.api.auth.model;

/** {@code phone} is a 10-digit Indian mobile number (no +91). Validated in the service so errors carry a code. */
public record SendOtpRequest(String phone) {
}
