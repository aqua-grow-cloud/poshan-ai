package com.poshanai.payment.internal;

import com.poshanai.payment.RefundPaid;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RefundSteps {

    private final RefundRepository refundRepository;
    private final Invoices invoices;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional
    public void done(UUID refundId) {
        Refund refund = refundRepository.findByIdForUpdate(refundId).orElseThrow();
        if (!refund.paid(clock.instant())) {
            return;
        }
        invoices.issueFor(refund);
        applicationEventPublisher.publishEvent(
                new RefundPaid(refund.getId(), refund.getUserId(), refund.getAmountCents(), refund.getReason()));
    }
}
