package com.poshanai.payment;

import java.util.Currency;

/**
 * The payment provider. The customer enters card data on the provider's own page; we only ever hold the reference it
 * returns. Every method can be repeated with the same key without doing anything twice, and throws
 * {@code ExternalServiceException} when nobody can say what happened.
 */
public interface PaymentProvider {

    enum Outcome {
        SUCCEEDED,
        DECLINED,
        ACTION_REQUIRED
    }

    /** @param actionUrl where the customer confirms the payment with their bank; only for ACTION_REQUIRED */
    record Answer(Outcome outcome, String actionUrl) {}

    Answer charge(String key, int amountCents, Currency currency, String paymentMethod);

    /** What has become of an earlier charge. */
    Answer find(String key);

    /** Gives an unfinished charge up for good. Answers SUCCEEDED if it had been paid before, else DECLINED. */
    Answer cancel(String key);

    /** In the currency of the charge. */
    void refund(String key, String chargeKey, int amountCents);
}
