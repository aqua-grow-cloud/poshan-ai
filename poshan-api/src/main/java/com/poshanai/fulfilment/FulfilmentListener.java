package com.poshanai.fulfilment;

import com.poshanai.fulfilment.internal.BatchRepository;
import com.poshanai.fulfilment.internal.DeliveryRunRepository;
import com.poshanai.fulfilment.internal.DeliverySteps;
import com.poshanai.fulfilment.internal.FulfilmentSteps;
import com.poshanai.fulfilment.internal.Withdrawals;
import com.poshanai.ordering.MealsCancelled;
import com.poshanai.partner.VerificationDecided;
import com.poshanai.partner.VerificationStatus;
import com.poshanai.platform.ConditionalOnCommercial;
import java.util.EnumSet;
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
    private final DeliveryRunRepository deliveryRunRepository;
    private final DeliverySteps deliverySteps;

    /** Somebody stopped meals that were ordered: a customer with an allergy, a blocked recipe, a late cancellation. */
    @Async
    @TransactionalEventListener
    void on(MealsCancelled event) {
        withdrawals.drop(event.customerMealIds(), "Stopped (" + event.reason().words() + ")");
    }

    /** A suspension counts at once, not with the next timed run. */
    @Async
    @TransactionalEventListener
    void on(VerificationDecided event) {
        if (event.to() != VerificationStatus.SUSPENDED) {
            return;
        }
        if (event.kitchenId() == null) {
            deliveryRunRepository.findByStatusIn(EnumSet.of(RunStatus.ACCEPTED)).stream()
                    .filter(run -> event.organisationId().equals(run.getCourierId()))
                    .forEach(run -> deliverySteps.check(run.getId()));
        } else {
            batchRepository.findByStatusIn(BatchStatus.TAKING_CAPACITY).stream()
                    .filter(batch -> batch.getKitchenId().equals(event.kitchenId()))
                    .forEach(batch -> fulfilmentSteps.checkKitchen(batch.getId()));
        }
    }
}
