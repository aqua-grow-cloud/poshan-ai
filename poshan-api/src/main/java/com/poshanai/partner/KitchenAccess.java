package com.poshanai.partner;

import java.util.UUID;

/** What the caller may do in one kitchen. */
public record KitchenAccess(
        UUID kitchenId,
        UUID organisationId,
        UUID areaId,
        boolean owner,
        boolean mayAcceptWork,
        boolean mayHandleFood) {}
