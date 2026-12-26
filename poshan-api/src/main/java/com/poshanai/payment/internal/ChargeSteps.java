package com.poshanai.payment.internal;

import com.poshanai.payment.ChargeStatus;
import com.poshanai.payment.PaymentProvider;
import com.poshanai.platform.BusinessRuleViolationException;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The database halves of a payment. The call to the provider lies between two of these, outside any transaction. */
@Service
@RequiredArgsConstructor
public class ChargeSteps {

    /** What to ask the provider next. */
    public record Request(String key, int amountCents, String market, String paymentMethod, ChargeStatus status) {

        /** Leaves out the payment method. */
        @Override
        public String toString() {
            return "Request[key=" + key + "]";
        }
    }

    private final ChargeRepository chargeRepository;
    private final Invoices invoices;
    private final Clock clock;

    @Transactional
    public Request begin(UUID chargeId) {
        Charge charge = find(chargeId);
        charge.beginAttempt();
        return request(charge);
    }

    @Transactional
    public Request beginClosing(UUID chargeId) {
        Charge charge = find(chargeId);
        charge.close();
        return request(charge);
    }

    @Transactional
    public ChargeStatus record(UUID chargeId, String key, PaymentProvider.Answer answer) {
        Charge charge = find(chargeId);
        boolean paidBefore = charge.getStatus() == ChargeStatus.SUCCEEDED;
        charge.answered(key, answer, clock.instant());
        if (!paidBefore && charge.getStatus() == ChargeStatus.SUCCEEDED) {
            invoices.issueFor(charge);
        }
        return charge.getStatus();
    }

    @Transactional
    public Request changeMethod(UUID chargeId, String paymentMethod) {
        Charge charge = find(chargeId);
        if (charge.getStatus() == ChargeStatus.IN_PROGRESS || charge.getStatus() == ChargeStatus.CLOSING) {
            throw new BusinessRuleViolationException("The last payment is still being checked. Try again in a minute.");
        }
        charge.useMethod(paymentMethod);
        return request(charge);
    }

    private static Request request(Charge charge) {
        return new Request(
                charge.key(),
                charge.getAmountCents(),
                charge.getMarket(),
                charge.getPaymentMethod(),
                charge.getStatus());
    }

    private Charge find(UUID chargeId) {
        return chargeRepository.findByIdForUpdate(chargeId).orElseThrow();
    }
}
