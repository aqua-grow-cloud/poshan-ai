package com.poshanai.identity;

import java.util.UUID;

/** Somebody needs a (new) link to confirm their email address. The id is of this request, not of a person. */
public record EmailVerificationRequested(UUID eventId, UUID userId) {}
