package com.poshanai.offering;

import java.time.LocalDate;
import java.util.UUID;

public record LicenceEnding(UUID eventId, UUID organisationId, String recipeName, LocalDate until) {}
