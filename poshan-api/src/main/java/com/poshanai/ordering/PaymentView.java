package com.poshanai.ordering;

import com.poshanai.payment.ChargeStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** @param actionUrl where the customer confirms the payment with their bank */
public record PaymentView(
        ChargeStatus status, @Schema(nullable = true) String actionUrl) {}
