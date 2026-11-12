package com.poshanai.platform;

/** The request is valid but conflicts with the current state (duplicate, already used, last admin). */
public final class BusinessRuleViolationException extends DomainException {

    public BusinessRuleViolationException(String message) {
        super(message);
    }
}
