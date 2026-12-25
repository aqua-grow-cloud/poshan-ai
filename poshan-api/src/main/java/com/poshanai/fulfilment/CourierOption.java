package com.poshanai.fulfilment;

import java.util.List;
import java.util.UUID;

/** @param obstacles empty when this partner can take the run */
public record CourierOption(UUID organisationId, String name, boolean worksThen, List<String> obstacles) {}
