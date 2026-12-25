package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.BatchStatus;
import com.poshanai.fulfilment.BoxStatus;
import com.poshanai.fulfilment.CaseKind;
import com.poshanai.platform.BusinessRuleViolationException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Completes the handover once both sides have confirmed the same boxes. */
@Component
@RequiredArgsConstructor
public class Handover {

    private final BatchRepository batchRepository;
    private final BatchMealRepository batchMealRepository;
    private final BoxRepository boxRepository;
    private final BoxMealRepository boxMealRepository;
    private final DeliveryRunRepository deliveryRunRepository;
    private final DeliveryRepository deliveryRepository;
    private final RunMeals runMeals;
    private final RunOffers runOffers;
    private final RunCases runCases;
    private final BatchSheets batchSheets;
    private final Pay pay;

    /** Everything a handover can change, in the order in which locks are taken everywhere. */
    public record Locked(DeliveryRun run, Map<UUID, Box> boxes, Map<UUID, Batch> batches, List<BoxMeal> meals) {}

    public Locked lock(UUID runId) {
        List<UUID> boxIds =
                runMeals.openStops(runId).stream().map(Delivery::getBoxId).toList();
        List<BoxMeal> meals = boxMealRepository.findByBoxIdInAndRemovedFalseOrderByCode(boxIds);
        Map<UUID, Batch> batches =
                batchRepository
                        .findAllForUpdate(meals.stream()
                                .map(BoxMeal::getBatchId)
                                .distinct()
                                .toList())
                        .stream()
                        .collect(Collectors.toMap(Batch::getId, Function.identity()));
        Map<UUID, Box> boxes = boxRepository.findAllForUpdate(boxIds).stream()
                .collect(Collectors.toMap(Box::getId, Function.identity()));
        return new Locked(deliveryRunRepository.findAllForUpdate(List.of(runId)).getFirst(), boxes, batches, meals);
    }

    /** The boxes both sides have scanned; refused while one side has scanned a box that the other has not. */
    public List<Delivery> scanned(DeliveryRun run) {
        List<Delivery> stops = runMeals.openStops(run.getId());
        boolean fromKitchen = run.getTakenOverFrom() == null;
        if (fromKitchen
                && stops.stream()
                        .anyMatch(
                                stop -> (stop.getKitchenScannedAt() == null) != (stop.getDriverScannedAt() == null))) {
            throw new BusinessRuleViolationException("Kitchen and driver have not scanned the same boxes yet.");
        }
        List<Delivery> scanned =
                stops.stream().filter(stop -> stop.getDriverScannedAt() != null).toList();
        if (scanned.isEmpty()) {
            throw new BusinessRuleViolationException("No box has been scanned.");
        }
        return scanned;
    }

    public void requireCold(Locked locked, BigDecimal celsius) {
        for (Batch batch : locked.batches().values()) {
            BatchSheets.temperatureProblem(batchSheets.of(batch), null, celsius).ifPresent(problem -> {
                throw new BusinessRuleViolationException(problem);
            });
        }
    }

    public void complete(Locked locked) {
        DeliveryRun run = locked.run();
        List<Delivery> taken = scanned(run);
        Set<UUID> boxIds = taken.stream().map(Delivery::getBoxId).collect(Collectors.toSet());
        taken.forEach(Delivery::collected);
        run.collected(taken.size());
        if (run.getTakenOverFrom() == null) {
            boxIds.forEach(id -> locked.boxes().get(id).handOver());
            List<BoxMeal> meals = locked.meals().stream()
                    .filter(meal -> boxIds.contains(meal.getBoxId()))
                    .toList();
            pay.cooked(locked.batches(), meals);
            meals.stream()
                    .map(BoxMeal::getBatchId)
                    .distinct()
                    .forEach(id -> finishIfAllGone(locked.batches().get(id)));
        }
        missing(run, boxIds);
    }

    /** What is not there yet gets a run of its own, so that the others can leave. */
    private void missing(DeliveryRun run, Set<UUID> taken) {
        List<Delivery> left = runMeals.openStops(run.getId()).stream()
                .filter(stop -> !taken.contains(stop.getBoxId()))
                .toList();
        if (left.isEmpty()) {
            return;
        }
        DeliveryRun next = deliveryRunRepository.save(run.followUp(run.getTakenOverFrom() != null));
        for (int i = 0; i < left.size(); i++) {
            left.get(i).moveTo(next.getId(), i + 1);
        }
        next.search();
        runCases.open(CaseKind.BOX_MISSING, next, true, "missing when run " + run.getCode() + " was handed over.");
        runOffers.next(next);
    }

    private void finishIfAllGone(Batch batch) {
        List<UUID> meals =
                batchMealRepository.findByBatchIdInAndActiveTrueOrderByCustomerMealId(List.of(batch.getId())).stream()
                        .map(BatchMeal::getCustomerMealId)
                        .toList();
        Set<UUID> boxIds = boxMealRepository.findByCustomerMealIdInAndRemovedFalse(meals).stream()
                .map(BoxMeal::getBoxId)
                .collect(Collectors.toSet());
        if (boxRepository.findByIdIn(boxIds).stream().allMatch(box -> box.getStatus() == BoxStatus.HANDED_OVER)) {
            if (batch.getStatus() == BatchStatus.PREPARED) {
                batch.packed();
            }
            batch.handedOver();
        }
    }
}
