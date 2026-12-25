package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.RunStatus;
import com.poshanai.ordering.ConfirmedMeal;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.ordering.MealStatus;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Which meals of a case still have no outcome. */
@Component
@RequiredArgsConstructor
public class CaseOutcomes {

    private final MealProgressService mealProgressService;
    private final BatchMealRepository batchMealRepository;
    private final BatchRepository batchRepository;
    private final BoxMealRepository boxMealRepository;
    private final DeliveryRepository deliveryRepository;
    private final DeliveryRunRepository deliveryRunRepository;

    public List<ConfirmedMeal> unsettled(WorkCase workCase) {
        List<ConfirmedMeal> open = mealProgressService.of(workCase.getCustomerMealIds()).stream()
                .filter(meal -> !meal.status().isFinal())
                .toList();
        switch (workCase.getKind()) {
            case NO_COURIER, BOX_MISSING, COURIER_BREAKDOWN -> {
                return inRuns(open, RunStatus.WITHOUT_DRIVER);
            }
            case PICKUP_LATE -> {
                return inRuns(open, EnumSet.of(RunStatus.SUGGESTED, RunStatus.SEARCHING, RunStatus.ACCEPTED));
            }
            case DELIVERY_LATE -> {
                return open;
            }
            case NO_KITCHEN, KITCHEN_PROBLEM, KITCHEN_NOT_ALLOWED -> {}
        }
        Set<UUID> held = heldBy(workCase);
        return open.stream()
                .filter(meal -> meal.status() == MealStatus.SCHEDULED
                        || meal.status() == MealStatus.ASSIGNED
                        || held.contains(meal.id()))
                .toList();
    }

    /** Meals whose box is in a run of one of these states. */
    private List<ConfirmedMeal> inRuns(List<ConfirmedMeal> meals, Set<RunStatus> statuses) {
        Map<UUID, UUID> boxes = new HashMap<>();
        boxMealRepository
                .findByCustomerMealIdInAndRemovedFalse(
                        meals.stream().map(ConfirmedMeal::id).toList())
                .forEach(meal -> boxes.put(meal.getCustomerMealId(), meal.getBoxId()));
        Set<UUID> waiting = deliveryRepository.findByBoxIdIn(Set.copyOf(boxes.values())).stream()
                .filter(stop -> statuses.contains(deliveryRunRepository
                        .findById(stop.getRunId())
                        .orElseThrow()
                        .getStatus()))
                .map(Delivery::getBoxId)
                .collect(Collectors.toSet());
        return meals.stream()
                .filter(meal -> boxes.containsKey(meal.id()) && waiting.contains(boxes.get(meal.id())))
                .toList();
    }

    private Set<UUID> heldBy(WorkCase workCase) {
        return batchMealRepository
                .findByBatchIdInAndActiveTrueOrderByCustomerMealId(
                        batchRepository.findByHeldBy(workCase.getId()).stream()
                                .map(Batch::getId)
                                .toList())
                .stream()
                .map(BatchMeal::getCustomerMealId)
                .collect(Collectors.toSet());
    }
}
