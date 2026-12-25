package com.poshanai.fulfilment;

import java.util.List;
import java.util.UUID;

/** @param brokenRules empty when the kitchen can take the work */
public record KitchenOption(UUID kitchenId, String name, int freePortions, List<String> brokenRules) {}
