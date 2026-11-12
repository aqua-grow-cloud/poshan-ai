package com.poshanai.platform;

/** The caller is known but may not do this (wrong role, disabled account). */
public final class OperationNotAllowedException extends DomainException {

    public OperationNotAllowedException(String message) {
        super(message);
    }
}
