package com.poshanai.fulfilment;

import java.time.Instant;
import java.util.UUID;

/** A critical case needs an operator. {@code unattended} when nobody has taken it after 15 minutes. */
public record CaseAlert(
        UUID eventId, UUID caseId, String market, CaseKind kind, Instant deadline, boolean unattended) {}
