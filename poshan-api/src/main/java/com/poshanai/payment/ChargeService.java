package com.poshanai.payment;

import com.poshanai.market.MarketService;
import com.poshanai.payment.internal.Charge;
import com.poshanai.payment.internal.ChargeRepository;
import com.poshanai.payment.internal.ChargeSteps;
import com.poshanai.platform.ExternalServiceException;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Takes money, once per reference, whatever happens in between. */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class ChargeService {

    private final ChargeRepository chargeRepository;
    private final ChargeSteps chargeSteps;
    private final PaymentProvider paymentProvider;
    private final MarketService marketService;
    private final Clock clock;

    /** Notes what is owed. Nothing is charged yet. */
    @Transactional
    public UUID open(ChargeOrder order) {
        return chargeRepository
                .findByReference(order.reference())
                .orElseGet(() -> chargeRepository.save(new Charge(order, clock.instant())))
                .getId();
    }

    @Transactional(readOnly = true)
    public ChargeView view(UUID chargeId) {
        return chargeRepository.findById(chargeId).map(ChargeService::toView).orElseThrow();
    }

    @Transactional(readOnly = true)
    public List<MoneyLine> lines(UUID chargeId) {
        return chargeRepository
                .findById(chargeId)
                .map(charge -> List.copyOf(charge.getLines()))
                .orElseThrow();
    }

    /**
     * Charges, or finds out what became of an earlier attempt. Safe to call again at any time: an attempt with an
     * unknown outcome is repeated with its own key. IN_PROGRESS means that the provider did not answer.
     */
    @Transactional(propagation = Propagation.NEVER)
    public ChargeStatus collect(UUID chargeId) {
        ChargeStatus before = view(chargeId).status();
        if (before.isFinal() || before == ChargeStatus.CLOSING) {
            return before;
        }
        ChargeSteps.Request request = chargeSteps.begin(chargeId);
        if (request.status().isFinal()) {
            return request.status();
        }
        try {
            PaymentProvider.Answer answer = request.status() == ChargeStatus.ACTION_REQUIRED
                    ? paymentProvider.find(request.key())
                    : paymentProvider.charge(
                            request.key(),
                            request.amountCents(),
                            marketService.require(request.market()).currency(),
                            request.paymentMethod());
            return chargeSteps.record(chargeId, request.key(), answer);
        } catch (ExternalServiceException unreachable) {
            log.warn("The payment provider did not answer for charge {}", chargeId);
            return request.status();
        }
    }

    /** Uses another card for what is still owed. An unfinished confirmation with the old card is given up first. */
    @Transactional(propagation = Propagation.NEVER)
    public void changeMethod(UUID chargeId, String paymentMethod) {
        ChargeSteps.Request request = chargeSteps.changeMethod(chargeId, paymentMethod);
        if (request.status() == ChargeStatus.ACTION_REQUIRED) {
            chargeSteps.record(chargeId, request.key(), paymentProvider.cancel(request.key()));
        }
    }

    /**
     * Gives up on what is owed.
     *
     * @return CLOSED, or SUCCEEDED when it had been paid after all, or CLOSING when the provider did not answer and
     *     this has to be called again
     */
    @Transactional(propagation = Propagation.NEVER)
    public ChargeStatus close(UUID chargeId) {
        ChargeSteps.Request request = chargeSteps.beginClosing(chargeId);
        if (request.status() != ChargeStatus.CLOSING) {
            return request.status();
        }
        try {
            return chargeSteps.record(chargeId, request.key(), paymentProvider.cancel(request.key()));
        } catch (ExternalServiceException unreachable) {
            log.warn("The payment provider did not answer when giving up charge {}", chargeId);
            return ChargeStatus.CLOSING;
        }
    }

    private static ChargeView toView(Charge charge) {
        return new ChargeView(
                charge.getId(),
                charge.getStatus(),
                charge.getAmountCents(),
                charge.getRefundedCents(),
                charge.getAttempts(),
                charge.getActionUrl());
    }
}
