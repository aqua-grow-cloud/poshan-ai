package com.poshanai.platform;

/**
 * A deliberate business failure raised by a service. It says what went wrong in domain terms and knows
 * nothing about HTTP; the web layer ({@link GlobalExceptionHandler}) decides how to report it.
 *
 * <p>The message is fixed text written by the caller. It must never echo request content, tokens, emails
 * or another family's data.
 */
public abstract sealed class DomainException extends RuntimeException
        permits AuthenticationRequiredException,
                InvalidInputException,
                ResourceNotFoundException,
                OperationNotAllowedException,
                BusinessRuleViolationException,
                ExternalServiceException,
                TooManyRequestsException {

    protected DomainException(String message) {
        super(message);
    }
}
