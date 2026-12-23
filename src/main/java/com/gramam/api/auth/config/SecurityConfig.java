package com.gramam.api.auth.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.gramam.api.auth.exception.AuthErrorCode;
import com.gramam.api.auth.exception.AuthException;

/**
 * Stateless bearer-token security. Public: the sign-in endpoints, the schemes list and health checks. Everything
 * else needs a valid access token, so a new endpoint is protected unless it is added to the list below on purpose.
 */
@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationEntryPoint authEntryPoint,
			@Qualifier("corsConfigurationSource") CorsConfigurationSource corsSource) throws Exception {
		http.csrf(AbstractHttpConfigurer::disable)
			.cors(cors -> cors.configurationSource(corsSource))
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(auth -> auth
				.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
				.requestMatchers(HttpMethod.POST, "/api/v1/auth/otp/send", "/api/v1/auth/otp/verify",
						"/api/v1/auth/refresh", "/api/v1/auth/logout")
				.permitAll()
				.requestMatchers(HttpMethod.GET, "/api/v1/schemes", "/api/v1/schemes/**")
				.permitAll()
				.requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info")
				.permitAll()
				.anyRequest()
				.authenticated())
			.exceptionHandling(handling -> handling.authenticationEntryPoint(authEntryPoint))
			.oauth2ResourceServer(
					resource -> resource.jwt(Customizer.withDefaults()).authenticationEntryPoint(authEntryPoint));
		return http.build();
	}

	/**
	 * Answers a missing, invalid or expired token with the same problem-detail format as every other error. An
	 * expired token is {@code token_expired} (the app refreshes and retries); anything else is {@code session_expired}.
	 */
	@Bean
	AuthenticationEntryPoint authEntryPoint(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
		return (request, response, exception) -> {
			boolean expired = exception instanceof InvalidBearerTokenException
					&& exception.getMessage() != null && exception.getMessage().contains("expired");
			AuthException error = expired
					? AuthException.of(AuthErrorCode.TOKEN_EXPIRED, "The access token has expired.")
					: AuthException.of(AuthErrorCode.SESSION_EXPIRED, "Sign in to continue.");
			resolver.resolveException(request, response, null, error);
		};
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOriginPatterns(properties.allowedOriginPatterns());
		config.setAllowedMethods(List.of("GET", "POST", "PUT", "OPTIONS"));
		config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
		config.setMaxAge(3600L);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", config);
		return source;
	}
}
