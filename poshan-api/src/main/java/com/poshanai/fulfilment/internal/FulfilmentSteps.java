package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.BatchStatus;
import com.poshanai.fulfilment.CaseKind;
import com.poshanai.ordering.ConfirmedMeal;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.ordering.MealReason;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.PartnerEligibilityService;
import com.poshanai.servicearea.WeekClock;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The timed steps, each in a transaction of its own. All of them can be repeated. */
@Service
@RequiredArgsConstructor
public class FulfilmentSteps {

    private final BatchRepository batchRepository;
    private final BatchMealRepository batchMealRepository;
    private final MealProgressService mealProgressService;
    private final Withdrawals withdrawals;
    private final Cases cases;
    private final KitchenService kitchenService;
    private final PartnerEligibilityService partnerEligibilityService;
    private final FulfilmentClock fulfilmentClock;
    private final WeekClock weekClock;
    private final Clock clock;

    /** No answer counts as a no (BR-20). */
    @Transactional
    public void expire(UUID batchId) {
        Batch batch = locked(batchId);
        if (batch.getStatus() == BatchStatus.PROPOSED && !clock.instant().isBefore(batch.getRespondBy())) {
            withdrawals.release(batch, BatchStatus.EXPIRED, "No answer in time", null);
        }
    }

    /** Meals nobody can be found for any more, planned or not, are cancelled and refunded in one step. */
    @Transactional
    public void giveUpLate(UUID areaId, LocalDate week) {
        List<ConfirmedMeal> late = mealProgressService.withoutKitchen(areaId, week).stream()
                .filter(meal -> !clock.instant().isBefore(fulfilmentClock.giveUpAt(areaId, meal)))
                .toList();
        withdrawals.giveUp(late.stream().map(ConfirmedMeal::id).toList(), MealReason.NO_KITCHEN);
    }

    /** A problem that nobody solved before the boxes would have to leave. */
    @Transactional
    public void giveUpHeld(UUID batchId) {
        Batch batch = locked(batchId);
        List<BatchMeal> meals = batchMealRepository.findByBatchIdInAndActiveTrueOrderByCustomerMealId(List.of(batchId));
        if (batch.getHeldBy() == null) {
            return;
        }
        withdrawals.giveUp(
                meals.stream()
                        .filter(meal -> !clock.instant()
                                .isBefore(fulfilmentClock.pickupAt(
                                        batch.getAreaId(), meal.getWindow(), batch.getServiceDate())))
                        .map(BatchMeal::getCustomerMealId)
                        .toList(),
                MealReason.KITCHEN_FAILED);
    }

    /** Work of a kitchen that is suspended, or whose papers run out, goes to the operator's queue. */
    @Transactional
    public void checkKitchen(UUID batchId) {
        Batch batch = locked(batchId);
        LocalDate today = weekClock.today(batch.getAreaId());
        LocalDate day = batch.getProductionDate().isBefore(today) ? today : batch.getProductionDate();
        if (batch.getHeldBy() != null || partnerEligibilityService.kitchenMayWork(batch.getKitchenId(), day)) {
            return;
        }
        BatchStatus status = batch.getStatus();
        boolean started =
                status == BatchStatus.IN_PREPARATION || status == BatchStatus.PREPARED || status == BatchStatus.PACKED;
        if (!started
                && !EnumSet.of(BatchStatus.PLANNED, BatchStatus.PROPOSED, BatchStatus.ACCEPTED)
                        .contains(status)) {
            return;
        }
        List<BatchMeal> meals = batchMealRepository.findByBatchIdInAndActiveTrueOrderByCustomerMealId(List.of(batchId));
        String kitchen = kitchenService.namesOf(List.of(batch.getKitchenId())).get(batch.getKitchenId());
        WorkCase opened = cases.open(new NewCase(
                CaseKind.KITCHEN_NOT_ALLOWED,
                "KITCHEN_NOT_ALLOWED/" + batch.getKitchenId() + "/" + batch.getWeek(),
                batch.getAreaId(),
                batch.getWeek(),
                batch.getKitchenId(),
                true,
                kitchen + " may not work at the moment: it is suspended, or a document is missing or has expired.",
                meals.stream()
                        .map(meal ->
                                fulfilmentClock.pickupAt(batch.getAreaId(), meal.getWindow(), batch.getServiceDate()))
                        .min(Comparator.naturalOrder())
                        .orElse(clock.instant()),
                meals.stream().map(BatchMeal::getCustomerMealId).toList()));
        if (started) {
            batch.hold(opened.getId());
        } else {
            withdrawals.release(batch, BatchStatus.CANCELLED, "The kitchen may not work", null);
        }
    }

    private Batch locked(UUID batchId) {
        return batchRepository.findAllForUpdate(List.of(batchId)).getFirst();
    }
}
