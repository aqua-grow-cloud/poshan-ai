package com.poshanai.ordering;

import com.poshanai.customer.AllergyReported;
import com.poshanai.customer.DietaryProfileChanged;
import com.poshanai.offering.PlanPublished;
import com.poshanai.offering.PlanRetired;
import com.poshanai.offering.RecipeBlocked;
import com.poshanai.ordering.internal.Subscription;
import com.poshanai.ordering.internal.SubscriptionChanges;
import com.poshanai.ordering.internal.SubscriptionRepository;
import com.poshanai.ordering.internal.SubscriptionSteps;
import com.poshanai.platform.ConditionalOnCommercial;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Reacts to what happens to plans, recipes and customers' wishes. Every step can be repeated. */
@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class OrderListener {

    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionSteps subscriptionSteps;
    private final SubscriptionChanges subscriptionChanges;
    private final MealProgressService mealProgressService;

    @Async
    @TransactionalEventListener
    void on(DietaryProfileChanged event) {
        runningOf(event.userId()).forEach(subscriptionSteps::refresh);
    }

    @Async
    @TransactionalEventListener
    void on(AllergyReported event) {
        runningOf(event.userId()).forEach(subscriptionChanges::stopForAllergy);
    }

    @Async
    @TransactionalEventListener
    void on(PlanPublished event) {
        subscriptionRepository.findIdsOfPlan(event.planId()).forEach(subscriptionSteps::refresh);
    }

    @Async
    @TransactionalEventListener
    void on(PlanRetired event) {
        subscriptionRepository
                .findIdsOfPlan(event.planId())
                .forEach(id -> subscriptionChanges.planRetired(id, event.from()));
    }

    @Async
    @TransactionalEventListener
    void on(RecipeBlocked event) {
        mealProgressService.cancel(mealProgressService.unfinishedOfRecipe(event.recipeId()), MealReason.SAFETY);
    }

    private List<UUID> runningOf(UUID userId) {
        return subscriptionRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(subscription -> subscription.getStatus() != SubscriptionStatus.ENDED)
                .map(Subscription::getId)
                .toList();
    }
}
