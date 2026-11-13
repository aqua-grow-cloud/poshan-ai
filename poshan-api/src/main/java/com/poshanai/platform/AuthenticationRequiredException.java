package com.poshanai.platform;

/** The caller must sign in (again) before this can work. Reported as 401, so the web app shows the sign-in page. */
public final class AuthenticationRequiredException extends DomainException {

    public AuthenticationRequiredException(String message) {
        super(message);
    }
}
