package com.poshanai.offering;

import java.util.UUID;

public record ContentReviewed(
        UUID eventId, UUID organisationId, ContentKind kind, String title, boolean approved, String reason) {}
