package com.gramam.api.common.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.gramam.api.auth.exception.AuthException;
import com.gramam.api.schemes.exception.SchemeNotFoundException;

/**
 * Renders errors as RFC 9457 problem details. Spring's own request errors (bad parameter types,
 * failed validation) are handled by the base class and come back as 400 problem details too.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	@ExceptionHandler(SchemeNotFoundException.class)
	ProblemDetail handleSchemeNotFound(SchemeNotFoundException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
		problem.setTitle("Scheme not found");
		return problem;
	}

	/**
	 * Sign-in failures. Besides the standard members, the problem detail carries {@code code} (what clients switch
	 * on), and where relevant {@code retryAfterSeconds} (also sent as {@code Retry-After}) and {@code attemptsLeft}.
	 */
	@ExceptionHandler(AuthException.class)
	ResponseEntity<ProblemDetail> handleAuth(AuthException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(ex.code().status(), ex.getMessage());
		problem.setTitle(ex.code().title());
		problem.setProperty("code", ex.code().wire());
		if (ex.retryAfterSeconds() != null) {
			problem.setProperty("retryAfterSeconds", ex.retryAfterSeconds());
		}
		if (ex.attemptsLeft() != null) {
			problem.setProperty("attemptsLeft", ex.attemptsLeft());
		}
		ResponseEntity.BodyBuilder response = ResponseEntity.status(ex.code().status());
		if (ex.retryAfterSeconds() != null) {
			response.header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.retryAfterSeconds()));
		}
		return response.body(problem);
	}
}
