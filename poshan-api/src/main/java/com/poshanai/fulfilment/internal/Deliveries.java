package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.RunStatus;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** What happens to deliveries when meals or boxes are stopped, whoever stops them. */
@Component
@RequiredArgsConstructor
public class Deliveries {

    private final DeliveryRepository deliveryRepository;
    private final DeliveryRunRepository deliveryRunRepository;
    private final RunMeals runMeals;
    private final BoxMealRepository boxMealRepository;
    private final Clock clock;

    /** Boxes that will not leave the kitchen. */
    public void boxesCancelled(Collection<UUID> boxIds) {
        lockRunsOf(boxIds);
        deliveryRepository.findByBoxIdIn(boxIds).stream()
                .filter(stop -> !stop.getStatus().isFinal())
                .forEach(stop -> stop.cancel("The box was cancelled.", clock.instant()));
        endEmptyRuns(boxIds);
    }

    /** Meals in boxes that a driver has already. The driver sees it at the stop. */
    public void stoppedOnTheWay(Collection<UUID> customerMealIds, String note) {
        Map<UUID, List<BoxMeal>> stopped =
                boxMealRepository.findByCustomerMealIdInAndRemovedFalse(customerMealIds).stream()
                        .collect(Collectors.groupingBy(BoxMeal::getBoxId));
        lockRunsOf(stopped.keySet());
        for (Delivery stop : deliveryRepository.findByBoxIdIn(stopped.keySet())) {
            if (stop.getStatus().isFinal()) {
                continue;
            }
            List<BoxMeal> inBox = boxMealRepository.findByBoxIdInAndRemovedFalseOrderByCode(List.of(stop.getBoxId()));
            if (customerMealIds.containsAll(
                    inBox.stream().map(BoxMeal::getCustomerMealId).toList())) {
                stop.cancel("Do not hand this box over. " + note, clock.instant());
            } else {
                stop.remark("Take these out before you hand the box over: "
                        + stopped.get(stop.getBoxId()).stream()
                                .map(BoxMeal::getCode)
                                .collect(Collectors.joining(", "))
                        + ". " + note);
            }
        }
        endEmptyRuns(stopped.keySet());
    }

    /** A run is over when its last stop has an outcome. */
    public void endIfDone(DeliveryRun run) {
        if (!RunStatus.OPEN.contains(run.getStatus())
                || !runMeals.openStops(run.getId()).isEmpty()) {
            return;
        }
        if (run.getStatus() == RunStatus.EN_ROUTE || run.getStatus() == RunStatus.COLLECTED) {
            run.finish(run.getNote(), clock.instant());
        } else {
            run.cancel("No box is left.");
        }
    }

    private void lockRunsOf(Collection<UUID> boxIds) {
        deliveryRunRepository.findAllForUpdate(runsOf(boxIds));
    }

    private void endEmptyRuns(Collection<UUID> boxIds) {
        runsOf(boxIds)
                .forEach(id -> endIfDone(deliveryRunRepository.findById(id).orElseThrow()));
    }

    private Set<UUID> runsOf(Collection<UUID> boxIds) {
        return deliveryRepository.findByBoxIdIn(boxIds).stream()
                .map(Delivery::getRunId)
                .collect(Collectors.toSet());
    }
}
