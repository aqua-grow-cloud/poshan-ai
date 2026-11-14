package com.poshanai.platform;

/** The caller used up an allowance (for example the AI plans of the day). Reported as 429. */
public final class TooManyRequestsException extends DomainException {

    public TooManyRequestsException(String message) {
        super(message);
    }
}
