package com.poshanai.partner;

import java.time.LocalDate;
import java.util.UUID;

public record DocumentExpiring(UUID eventId, UUID organisationId, DocumentType type, LocalDate validUntil) {}
