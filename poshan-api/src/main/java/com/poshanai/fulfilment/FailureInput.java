package com.poshanai.fulfilment;

import java.time.Instant;

/** @param at when it happened, if it is sent later; null for now */
public record FailureInput(DeliveryFailure reason, String note, String photoType, byte[] photo, Instant at) {}
