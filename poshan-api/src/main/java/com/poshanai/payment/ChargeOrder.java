package com.poshanai.payment;

import java.util.List;
import java.util.UUID;

/**
 * @param reference what the money is for; a second order for the same reference is the same charge
 * @param market the country whose currency the amounts are in
 * @param recipient name and address for the invoice
 * @param region the state something is delivered to; null where addresses have none
 */
public record ChargeOrder(
        UUID reference,
        UUID userId,
        String market,
        String paymentMethod,
        String recipient,
        String region,
        List<MoneyLine> lines) {

    public int amountCents() {
        return lines.stream().mapToInt(MoneyLine::amountCents).sum();
    }

    /** Leaves out what must not get into a log. */
    @Override
    public String toString() {
        return "ChargeOrder[reference=" + reference + "]";
    }
}
