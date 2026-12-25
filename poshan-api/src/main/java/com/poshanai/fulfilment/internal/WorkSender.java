package com.poshanai.fulfilment.internal;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.fulfilment.WorkProposed;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.KitchenView;
import com.poshanai.platform.Ids;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Sends planned work to its kitchen. */
@Component
@RequiredArgsConstructor
public class WorkSender {

    private final BatchMealRepository batchMealRepository;
    private final MealProgressService mealProgressService;
    private final KitchenService kitchenService;
    private final FulfilmentClock fulfilmentClock;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    /** @param by null when the system offers work on by itself */
    public void propose(List<Batch> batches, UUID by) {
        Instant now = clock.instant();
        Map<UUID, List<Batch>> sent = new LinkedHashMap<>();
        for (Batch batch : batches) {
            List<UUID> meals =
                    batchMealRepository
                            .findByBatchIdInAndActiveTrueOrderByCustomerMealId(List.of(batch.getId()))
                            .stream()
                            .map(BatchMeal::getCustomerMealId)
                            .toList();
            Instant giveUpAt = mealProgressService.of(meals).stream()
                    .map(meal -> fulfilmentClock.giveUpAt(batch.getAreaId(), meal))
                    .min(Comparator.naturalOrder())
                    .orElse(now);
            Instant respondBy = fulfilmentClock.respondBy(batch.getAreaId(), batch.getWeek(), giveUpAt);
            if (!now.isBefore(respondBy)) {
                continue;
            }
            batch.propose(now, respondBy);
            mealProgressService.assigned(meals);
            sent.computeIfAbsent(batch.getKitchenId(), unused -> new ArrayList<>())
                    .add(batch);
        }
        sent.forEach((kitchenId, own) -> {
            KitchenView kitchen = kitchenService.find(kitchenId).orElseThrow();
            int portions = own.stream().mapToInt(Batch::getPortions).sum();
            auditService.recordForOrganisation(
                    AuditAction.WORK_PROPOSED,
                    by,
                    kitchen.organisationId(),
                    "kitchen",
                    kitchenId,
                    Map.of("portions", String.valueOf(portions)));
            applicationEventPublisher.publishEvent(new WorkProposed(
                    Ids.newId(),
                    kitchen.organisationId(),
                    kitchenId,
                    kitchen.name(),
                    portions,
                    own.stream()
                            .map(Batch::getRespondBy)
                            .min(Comparator.naturalOrder())
                            .orElseThrow()));
        });
    }
}
