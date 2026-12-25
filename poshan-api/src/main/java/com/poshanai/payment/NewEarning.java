package com.poshanai.payment;

import java.time.LocalDate;
import java.util.UUID;

/** @param workId the portion or delivery; it is paid for only once, however often it is reported */
public record NewEarning(
        UUID organisationId, EarningKind kind, UUID workId, LocalDate day, String description, int amountCents) {}
