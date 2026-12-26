package com.poshanai.partner;

import java.util.UUID;

/**
 * An organisation the caller works for, with the caller's own role and rights in it.
 *
 * @param mayAcceptWork may answer offers of work; always true for an owner
 * @param hygieneConfirmed has confirmed their own hygiene instruction, without which nobody handles food
 */
public record MyOrganisationView(
        UUID id,
        String market,
        OrganisationType type,
        String name,
        OrganisationRole role,
        boolean mayAcceptWork,
        boolean hygieneConfirmed) {}
