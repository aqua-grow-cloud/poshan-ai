package com.poshanai.fulfilment.internal;

import com.poshanai.ordering.ConfirmedMeal;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.ordering.MealStatus;
import java.util.List;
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

    public List<ConfirmedMeal> unsettled(WorkCase workCase) {
        List<ConfirmedMeal> open = mealProgressService.of(workCase.getCustomerMealIds()).stream()
                .filter(meal -> !meal.status().isFinal())
                .toList();
        Set<UUID> held = heldBy(workCase);
        return open.stream()
                .filter(meal -> meal.status() == MealStatus.SCHEDULED
                        || meal.status() == MealStatus.ASSIGNED
                        || held.contains(meal.id()))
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
