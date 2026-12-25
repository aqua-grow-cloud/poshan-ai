package com.poshanai.payment;

import java.time.LocalDate;
import java.util.UUID;

public record StatementReady(UUID statementId, UUID organisationId, LocalDate month, int totalCents, boolean payable) {}
