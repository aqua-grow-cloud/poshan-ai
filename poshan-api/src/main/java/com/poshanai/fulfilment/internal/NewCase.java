package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.CaseKind;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.UUID;

public record NewCase(
        CaseKind kind,
        String key,
        UUID areaId,
        LocalDate week,
        UUID kitchenId,
        boolean critical,
        String cause,
        Instant deadline,
        Collection<UUID> customerMealIds) {}
