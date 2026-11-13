package com.poshanai.platform;

/** A system we depend on (the sign-in system) did not answer or refused our request. Reported as 502. */
public final class ExternalServiceException extends DomainException {

    public ExternalServiceException(String message) {
        super(message);
    }
}
