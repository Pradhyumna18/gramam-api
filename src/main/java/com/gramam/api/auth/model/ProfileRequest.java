package com.gramam.api.auth.model;

/** The profile of a verified account. {@code villageKey} is {@code name|district|state}. */
public record ProfileRequest(String name, String villageKey, String language) {
}
