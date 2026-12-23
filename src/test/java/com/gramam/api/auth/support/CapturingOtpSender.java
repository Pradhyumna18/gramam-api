package com.gramam.api.auth.support;

import java.util.ArrayList;
import java.util.List;

import com.gramam.api.auth.exception.AuthErrorCode;
import com.gramam.api.auth.exception.AuthException;
import com.gramam.api.auth.sms.OtpSender;

/** Remembers every code that was "sent", and can be told to fail. */
public class CapturingOtpSender implements OtpSender {

	public record Sent(String phone, String code) {
	}

	private final List<Sent> sent = new ArrayList<>();

	private boolean failing;

	public void failNextSends(boolean failing) {
		this.failing = failing;
	}

	@Override
	public void send(String phone, String code) {
		if (failing) {
			throw AuthException.of(AuthErrorCode.DELIVERY_FAILED, "The code could not be sent.");
		}
		sent.add(new Sent(phone, code));
	}

	public List<Sent> all() {
		return sent;
	}

	/** The code of the most recent message to this number. */
	public String lastCodeFor(String phone) {
		for (int i = sent.size() - 1; i >= 0; i--) {
			if (sent.get(i).phone().equals(phone)) {
				return sent.get(i).code();
			}
		}
		throw new IllegalStateException("No code was sent to " + phone);
	}
}
