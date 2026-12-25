package com.poshanai.partner;

import java.time.Instant;
import java.util.UUID;

public record OrganisationView(UUID id, OrganisationType type, String name, Instant createdAt) {}
