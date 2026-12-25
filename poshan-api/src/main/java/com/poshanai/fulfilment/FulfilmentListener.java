package com.poshanai.fulfilment;

import com.poshanai.fulfilment.internal.BatchRepository;
import com.poshanai.fulfilment.internal.FulfilmentSteps;
import com.poshanai.fulfilment.internal.Withdrawals;
import com.poshanai.ordering.MealsCancelled;
import com.poshanai.partner.VerificationDecided;
import com.poshanai.partner.VerificationStatus;
import com.poshanai.platform.ConditionalOnCommercial;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class FulfilmentListener {

    private final Withdrawals withdrawals;
    private final BatchRepository batchRepository;
    private final FulfilmentSteps fulfilmentSteps;

    /** Somebody stopped meals that were ordered: a customer with an allergy, a blocked recipe, a late cancellation. */
    @Async
    @TransactionalEventListener
    void on(MealsCancelled event) {
        withdrawals.drop(event.customerMealIds(), "Stopped (" + event.reason() + ")");
    }

    /** A suspension counts at once, not with the next timed run. */
    @Async
    @TransactionalEventListener
    void on(VerificationDecided event) {
        if (event.kitchenId() != null && event.to() == VerificationStatus.SUSPENDED) {
            batchRepository.findByStatusIn(BatchStatus.TAKING_CAPACITY).stream()
                    .filter(batch -> batch.getKitchenId().equals(event.kitchenId()))
                    .forEach(batch -> fulfilmentSteps.checkKitchen(batch.getId()));
        }
    }
}
