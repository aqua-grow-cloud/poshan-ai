package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.BatchStatus;
import com.poshanai.fulfilment.BoxStatus;
import com.poshanai.ordering.ConfirmedMeal;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.ordering.MealReason;
import com.poshanai.ordering.MealStatus;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Takes portions out of the work of the kitchens, whoever stopped them. */
@Service
@RequiredArgsConstructor
public class Withdrawals {

    private static final Set<MealStatus> COOKING =
            EnumSet.of(MealStatus.IN_PREPARATION, MealStatus.PACKED, MealStatus.OUT_FOR_DELIVERY);

    private final BatchRepository batchRepository;
    private final BatchMealRepository batchMealRepository;
    private final MealProgressService mealProgressService;
    private final Boxes boxes;
    private final BoxRepository boxRepository;
    private final BoxMealRepository boxMealRepository;
    private final Deliveries deliveries;

    /** Portions that were cancelled. The kitchen sees at once that there are fewer, and has to confirm it. */
    @Transactional
    public void drop(Collection<UUID> customerMealIds, String note) {
        Set<UUID> gone = withDriver(customerMealIds);
        if (!gone.isEmpty()) {
            deliveries.stoppedOnTheWay(gone, note);
        }
        dropInKitchen(customerMealIds.stream().filter(id -> !gone.contains(id)).toList(), note);
    }

    private void dropInKitchen(Collection<UUID> customerMealIds, String note) {
        if (customerMealIds.isEmpty()) {
            return;
        }
        Map<UUID, List<BatchMeal>> byBatch =
                batchMealRepository.findByCustomerMealIdInAndActiveTrue(customerMealIds).stream()
                        .collect(Collectors.groupingBy(BatchMeal::getBatchId));
        for (Batch batch : batchRepository.findAllForUpdate(byBatch.keySet())) {
            List<BatchMeal> lost = byBatch.get(batch.getId());
            lost.forEach(BatchMeal::end);
            boolean started = batch.getStatus() != BatchStatus.PLANNED
                    && batch.getStatus() != BatchStatus.PROPOSED
                    && batch.getStatus() != BatchStatus.ACCEPTED;
            batch.losePortions(lost.size(), lost.size() + " portions are not needed any more: " + note);
            if (batch.getPortions() == 0) {
                batch.end(started ? BatchStatus.FAILED : BatchStatus.CANCELLED, note, null);
            }
        }
        boxes.withdraw(customerMealIds);
    }

    /** What has left the kitchen stays in its records: it was cooked, and it has to be traceable. */
    private Set<UUID> withDriver(Collection<UUID> customerMealIds) {
        List<BoxMeal> inBoxes = boxMealRepository.findByCustomerMealIdInAndRemovedFalse(customerMealIds);
        Set<UUID> handedOver =
                boxRepository.findByIdIn(inBoxes.stream().map(BoxMeal::getBoxId).collect(Collectors.toSet())).stream()
                        .filter(box -> box.getStatus() == BoxStatus.HANDED_OVER)
                        .map(Box::getId)
                        .collect(Collectors.toSet());
        return inBoxes.stream()
                .filter(meal -> handedOver.contains(meal.getBoxId()))
                .map(BoxMeal::getCustomerMealId)
                .collect(Collectors.toSet());
    }

    /** Gives meals up: refunds them and takes them out of the work. */
    @Transactional
    public void giveUp(Collection<UUID> customerMealIds, MealReason reason) {
        Map<Boolean, List<UUID>> byProgress = mealProgressService.of(customerMealIds).stream()
                .filter(meal -> !meal.status().isFinal())
                .collect(Collectors.partitioningBy(
                        meal -> COOKING.contains(meal.status()),
                        Collectors.mapping(ConfirmedMeal::id, Collectors.toList())));
        drop(customerMealIds, "Stopped (" + reason.words() + ")");
        mealProgressService.failed(byProgress.get(true), reason);
        mealProgressService.cancel(byProgress.get(false), reason);
    }

    /** Ends a batch without food and lets its portions look for another kitchen. */
    @Transactional
    public List<UUID> release(Batch batch, BatchStatus target, String reason, UUID by) {
        List<BatchMeal> meals =
                batchMealRepository.findByBatchIdInAndActiveTrueOrderByCustomerMealId(List.of(batch.getId()));
        List<UUID> ids = meals.stream().map(BatchMeal::getCustomerMealId).toList();
        boolean kitchenKnew = batch.getStatus() != BatchStatus.PLANNED;
        meals.forEach(BatchMeal::end);
        batchMealRepository.flush();
        batch.end(target, reason, by);
        boxes.withdraw(ids);
        if (kitchenKnew) {
            mealProgressService.withoutKitchenAgain(ids);
        }
        return ids;
    }
}
