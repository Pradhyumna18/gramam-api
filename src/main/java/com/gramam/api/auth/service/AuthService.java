package com.gramam.api.auth.service;

import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.gramam.api.auth.exception.AuthErrorCode;
import com.gramam.api.auth.exception.AuthException;
import com.gramam.api.auth.model.OtpSendResponse;
import com.gramam.api.auth.model.ProfileRequest;
import com.gramam.api.auth.model.ProfileResponse;
import com.gramam.api.auth.model.SessionResponse;
import com.gramam.api.auth.model.UserAccount;
import com.gramam.api.auth.model.VerifyResponse;
import com.gramam.api.auth.repository.UserRepository;

/** Signing in, the profile and signing out. */
@Service
public class AuthService {

	/** Letters (any script, with combining marks), spaces, dots, apostrophes and hyphens: no digits or symbols. */
	private static final Pattern NAME = Pattern.compile("^[\\p{L}\\p{M} .'’-]+$");

	private static final Set<String> LANGUAGES = Set.of("en", "te");

	private static final int MAX_VILLAGE_KEY_LENGTH = 200;

	private final OtpService otp;

	private final SessionService sessions;

	private final UserRepository users;

	public AuthService(OtpService otp, SessionService sessions, UserRepository users) {
		this.otp = otp;
		this.sessions = sessions;
		this.users = users;
	}

	public OtpSendResponse sendOtp(String phone) {
		return otp.send(phone);
	}

	/** Checks the code. A number seen for the first time gets an account; the same number never gets a second one. */
	public VerifyResponse verifyOtp(String phone, String code) {
		String number = OtpService.requirePhone(phone);
		otp.verify(number, code);
		UserRepository.Lookup lookup = users.findOrCreateByPhone(number);
		SessionResponse session = sessions.start(lookup.user());
		return new VerifyResponse(session.accessToken(), session.refreshToken(), session.profile(), lookup.created());
	}

	public SessionResponse refresh(String refreshToken) {
		return sessions.refresh(refreshToken);
	}

	public void logout(String refreshToken) {
		sessions.end(refreshToken);
	}

	public ProfileResponse profile(String userId) {
		return find(userId).toResponse();
	}

	/** Completes the profile of a verified account. It can be done once. */
	public ProfileResponse completeProfile(String userId, ProfileRequest request) {
		UserAccount user = find(userId);
		if (user.profileComplete()) {
			throw AuthException.of(AuthErrorCode.DUPLICATE, "This account already has a profile.");
		}
		String name = request.name() == null ? "" : request.name().trim();
		if (name.length() < 2 || name.length() > 60 || !NAME.matcher(name).matches()) {
			throw invalid("The name must be 2 to 60 letters.");
		}
		if (request.language() == null || !LANGUAGES.contains(request.language())) {
			throw invalid("The language is not supported.");
		}
		if (!validVillageKey(request.villageKey())) {
			throw invalid("The village is not valid.");
		}
		return users.save(user.withProfile(name, request.villageKey(), request.language())).toResponse();
	}

	/**
	 * A village key is {@code name|district|state}. The API has no village list yet, so it checks the shape only;
	 * validate against the list once villages are served from here.
	 */
	private static boolean validVillageKey(String key) {
		if (key == null || key.length() > MAX_VILLAGE_KEY_LENGTH) {
			return false;
		}
		String[] parts = key.split("\\|", -1);
		if (parts.length != 3) {
			return false;
		}
		for (String part : parts) {
			if (part.isBlank()) {
				return false;
			}
		}
		return true;
	}

	private static AuthException invalid(String message) {
		return AuthException.of(AuthErrorCode.INVALID_PROFILE, message);
	}

	/** A valid token for a user this API no longer knows (for example after a restart) counts as an ended session. */
	private UserAccount find(String userId) {
		return users.findById(userId)
			.orElseThrow(() -> AuthException.of(AuthErrorCode.SESSION_EXPIRED,
					"Your session has ended. Please sign in again."));
	}
}
