package com.poshanai.partner;

import java.time.Instant;
import java.util.UUID;

public record OrganisationView(UUID id, String market, OrganisationType type, String name, Instant createdAt) {}
