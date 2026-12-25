package com.poshanai.partner;

import java.util.UUID;

/** An organisation the caller works for, with the caller's own role in it. */
public record MyOrganisationView(UUID id, OrganisationType type, String name, OrganisationRole role) {}
