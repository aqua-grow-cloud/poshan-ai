package com.poshanai.partner;

import java.util.Set;
import java.util.UUID;

/**
 * A member as the owners see them.
 *
 * @param kitchenIds the kitchens somebody without the owner role works in; an owner reaches all of them
 */
public record ColleagueView(
        UUID userId,
        String displayName,
        OrganisationRole role,
        boolean mayAcceptWork,
        boolean hygieneConfirmed,
        Set<UUID> kitchenIds) {}
