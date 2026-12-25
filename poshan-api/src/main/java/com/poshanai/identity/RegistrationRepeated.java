package com.poshanai.identity;

import java.util.UUID;

/** Somebody signed up with an email that already has an account: its owner is told, the form is not. */
public record RegistrationRepeated(UUID eventId, UUID userId) {}
