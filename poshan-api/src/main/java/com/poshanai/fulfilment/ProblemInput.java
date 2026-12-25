package com.poshanai.fulfilment;

import java.util.UUID;

/** @param replaceId an ingredient that is missing, with {@code substituteId} as the kitchen's suggestion, or null */
public record ProblemInput(ProblemReason reason, int portions, String note, UUID replaceId, UUID substituteId) {}
