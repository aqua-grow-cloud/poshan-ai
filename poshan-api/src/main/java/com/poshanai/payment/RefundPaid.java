package com.poshanai.payment;

import java.util.UUID;

public record RefundPaid(UUID refundId, UUID userId, String market, int amountCents, String reason) {}
