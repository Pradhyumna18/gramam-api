package com.gramam.api.auth.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.gramam.api.auth.model.LogoutRequest;
import com.gramam.api.auth.model.OtpSendResponse;
import com.gramam.api.auth.model.ProfileRequest;
import com.gramam.api.auth.model.ProfileResponse;
import com.gramam.api.auth.model.RefreshRequest;
import com.gramam.api.auth.model.SendOtpRequest;
import com.gramam.api.auth.model.SessionResponse;
import com.gramam.api.auth.model.VerifyOtpRequest;
import com.gramam.api.auth.model.VerifyResponse;
import com.gramam.api.auth.service.AuthService;

/**
 * Mobile-number sign-in. {@code otp/send}, {@code otp/verify}, {@code refresh} and {@code logout} are public;
 * {@code me} and {@code profile} need {@code Authorization: Bearer <accessToken>}.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	@PostMapping("/otp/send")
	public OtpSendResponse sendOtp(@RequestBody SendOtpRequest request) {
		return authService.sendOtp(request.phone());
	}

	@PostMapping("/otp/verify")
	public VerifyResponse verifyOtp(@RequestBody VerifyOtpRequest request) {
		return authService.verifyOtp(request.phone(), request.code());
	}

	@PostMapping("/refresh")
	public SessionResponse refresh(@RequestBody RefreshRequest request) {
		return authService.refresh(request.refreshToken());
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(@RequestBody LogoutRequest request) {
		authService.logout(request.refreshToken());
	}

	@GetMapping("/me")
	public ProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
		return authService.profile(jwt.getSubject());
	}

	@PutMapping("/profile")
	public ProfileResponse completeProfile(@AuthenticationPrincipal Jwt jwt, @RequestBody ProfileRequest request) {
		return authService.completeProfile(jwt.getSubject(), request);
	}
}
