package com.gramam.api.auth.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Browser origins allowed to call the API ({@code gramam.cors.allowed-origin-patterns}). Empty by default: the
 * native apps do not need CORS, only a web build served from another origin does.
 */
@ConfigurationProperties("gramam.cors")
public record CorsProperties(@DefaultValue List<String> allowedOriginPatterns) {
}
