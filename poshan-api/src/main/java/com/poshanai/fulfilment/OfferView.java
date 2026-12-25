package com.poshanai.fulfilment;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What a partner knows before saying yes: no name, no phone number, no street. */
public record OfferView(
        UUID id,
        String kitchen,
        String kitchenAddress,
        List<String> postcodes,
        int boxes,
        Instant pickupAt,
        Instant windowFrom,
        Instant windowTo,
        int payPerBoxCents,
        int payTotalCents,
        Instant respondBy) {}
