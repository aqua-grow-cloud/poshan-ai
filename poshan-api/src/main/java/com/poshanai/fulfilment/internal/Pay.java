package com.poshanai.fulfilment.internal;

import com.poshanai.offering.MealOfferService;
import com.poshanai.ordering.ConfirmedMeal;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.partner.KitchenService;
import com.poshanai.payment.EarningKind;
import com.poshanai.payment.EarningService;
import com.poshanai.payment.NewEarning;
import com.poshanai.payment.PartnerRateService;
import com.poshanai.payment.RateKind;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Reports finished work to the module that pays for it. */
@Component
@RequiredArgsConstructor
public class Pay {

    private final EarningService earningService;
    private final PartnerRateService partnerRateService;
    private final MealOfferService mealOfferService;
    private final KitchenService kitchenService;
    private final MealProgressService mealProgressService;

    /** A portion is finished for the kitchen when a driver has taken it. */
    public void cooked(Map<UUID, Batch> batches, List<BoxMeal> meals) {
        for (BoxMeal meal : meals) {
            Batch batch = batches.get(meal.getBatchId());
            earningService.earn(new NewEarning(
                    kitchenService.find(batch.getKitchenId()).orElseThrow().organisationId(),
                    EarningKind.PORTION_COOKED,
                    meal.getCustomerMealId(),
                    batch.getProductionDate(),
                    "Cooked: " + batch.getName(),
                    batch.getPayCents()));
        }
    }

    /** The driver is paid for the box, and whoever wrote the recipes for what was in it, if that was agreed. */
    public void delivered(DeliveryRun run, Delivery stop, Collection<UUID> customerMealIds) {
        LocalDate day = run.getWindow().dayFor(run.getServiceDate());
        earningService.earn(new NewEarning(
                run.getCourierId(), EarningKind.BOX_DELIVERED, stop.getId(), day, "Box delivered", run.getPayCents()));
        for (ConfirmedMeal meal : mealProgressService.of(customerMealIds)) {
            UUID author = mealOfferService
                    .asSold(meal.mealId(), meal.recipeVersionId())
                    .nutritionist()
                    .organisationId();
            partnerRateService
                    .on(author, RateKind.PORTION_CONTENT, meal.week())
                    .ifPresent(cents -> earningService.earn(new NewEarning(
                            author, EarningKind.PORTION_CONTENT, meal.id(), day, "Served: " + meal.name(), cents)));
        }
    }
}
