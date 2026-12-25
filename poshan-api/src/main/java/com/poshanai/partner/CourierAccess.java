package com.poshanai.partner;

import java.util.UUID;

/** @param mayAcceptWork may answer offers and choose the driver */
public record CourierAccess(UUID organisationId, boolean mayAcceptWork) {}
