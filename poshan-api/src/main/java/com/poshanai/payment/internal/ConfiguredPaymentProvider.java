package com.poshanai.payment.internal;

import com.poshanai.payment.PaymentProvider;
import com.poshanai.platform.ExternalServiceException;
import com.poshanai.platform.PoshanProperties;
import java.util.Currency;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Stands in until a payment provider is chosen. Switched off it takes no money, so nothing can be ordered;
 * {@code fake} moves no money either but says it did, and is for development and tests only. The payment method
 * decides the outcome: {@code test-declined}, {@code test-action}, {@code test-unreachable}, anything else succeeds.
 */
@Component
@RequiredArgsConstructor
class ConfiguredPaymentProvider implements PaymentProvider {

    private final PoshanProperties poshanProperties;

    @Override
    public Answer charge(String key, int amountCents, Currency currency, String paymentMethod) {
        requireFake();
        return switch (paymentMethod) {
            case "test-declined" -> new Answer(Outcome.DECLINED, null);
            case "test-action" ->
                new Answer(Outcome.ACTION_REQUIRED, poshanProperties.appBaseUrl() + "/test-bank#" + key);
            case "test-unreachable" -> throw new ExternalServiceException("The payment service does not answer.");
            default -> new Answer(Outcome.SUCCEEDED, null);
        };
    }

    /** The stand-in bank confirms every payment that is asked for again. */
    @Override
    public Answer find(String key) {
        requireFake();
        return new Answer(Outcome.SUCCEEDED, null);
    }

    @Override
    public Answer cancel(String key) {
        requireFake();
        return new Answer(Outcome.DECLINED, null);
    }

    @Override
    public void refund(String key, String chargeKey, int amountCents) {
        requireFake();
    }

    private void requireFake() {
        if (poshanProperties.commercial().paymentProvider() != PoshanProperties.Commercial.PaymentProvider.FAKE) {
            throw new ExternalServiceException("No payment service is configured.");
        }
    }
}
