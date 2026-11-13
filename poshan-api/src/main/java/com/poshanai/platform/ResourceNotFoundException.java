package com.poshanai.platform;

/** The thing does not exist for this caller. Also the answer for another family's ids, so their existence is not revealed. */
public final class ResourceNotFoundException extends DomainException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
