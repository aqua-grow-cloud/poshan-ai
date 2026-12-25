package com.poshanai.fulfilment.internal;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Which stops of a run are still open, and what is in their boxes. */
@Component
@RequiredArgsConstructor
public class RunMeals {

    private final DeliveryRepository deliveryRepository;
    private final BoxMealRepository boxMealRepository;

    public List<Delivery> openStops(UUID runId) {
        return deliveryRepository.findByRunIdOrderByStopNo(runId).stream()
                .filter(stop -> !stop.getStatus().isFinal())
                .toList();
    }

    public List<UUID> mealsOf(Collection<Delivery> stops) {
        return boxMealRepository
                .findByBoxIdInAndRemovedFalseOrderByCode(
                        stops.stream().map(Delivery::getBoxId).toList())
                .stream()
                .map(BoxMeal::getCustomerMealId)
                .toList();
    }
}
