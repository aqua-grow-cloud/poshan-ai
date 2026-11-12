package com.poshanai.platform;

/** The input breaks a rule that only the service can check (shape is checked on the request DTO). */
public final class InvalidInputException extends DomainException {

    public InvalidInputException(String message) {
        super(message);
    }
}
