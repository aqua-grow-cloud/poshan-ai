package com.poshanai.fulfilment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.fulfilment.internal.Allocator;
import com.poshanai.fulfilment.internal.Batch;
import com.poshanai.fulfilment.internal.BatchMeal;
import com.poshanai.fulfilment.internal.BatchMealRepository;
import com.poshanai.fulfilment.internal.BatchRepository;
import com.poshanai.fulfilment.internal.KitchenLoads;
import com.poshanai.fulfilment.internal.Withdrawals;
import com.poshanai.fulfilment.internal.WorkSender;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.offering.MealOffer;
import com.poshanai.offering.MealOfferService;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.partner.KitchenService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The operator checks the suggested kitchens, changes them within the rules, and sends the proposals. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AllocationService {

    private final BatchRepository batchRepository;
    private final BatchMealRepository batchMealRepository;
    private final Allocator allocator;
    private final KitchenLoads kitchenLoads;
    private final WorkSender workSender;
    private final Withdrawals withdrawals;
    private final MealProgressService mealProgressService;
    private final MealOfferService mealOfferService;
    private final KitchenService kitchenService;
    private final StaffAccessService staffAccessService;
    private final WeekClock weekClock;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public AllocationView overview(AccountView caller, UUID areaId, LocalDate week) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        List<Batch> batches = batchRepository.findByAreaIdAndWeekOrderByServiceDateAscNameAsc(areaId, week);
        Map<UUID, String> names =
                kitchenService.namesOf(batches.stream().map(Batch::getKitchenId).collect(Collectors.toSet()));
        List<Batch> active = batches.stream()
                .filter(batch -> BatchStatus.TAKING_CAPACITY.contains(batch.getStatus()))
                .toList();
        int allocated = batchMealRepository
                .findByBatchIdInAndActiveTrueOrderByCustomerMealId(
                        active.stream().map(Batch::getId).toList())
                .size();
        return new AllocationView(
                mealProgressService.confirmedPortions(areaId, week),
                allocated,
                allocator.waiting(areaId, week).size(),
                weekClock.deadline(BusinessParameter.FINAL_DECISION, areaId, week),
                batches.stream()
                        .map(batch -> toView(batch, names.get(batch.getKitchenId())))
                        .toList());
    }

    /** Sends everything that is planned to the kitchens. */
    @Transactional
    public AllocationView confirm(AccountView caller, UUID areaId, LocalDate week) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        List<UUID> planned = batchRepository.findByAreaIdAndWeekOrderByServiceDateAscNameAsc(areaId, week).stream()
                .filter(batch -> batch.getStatus() == BatchStatus.PLANNED)
                .map(Batch::getId)
                .toList();
        workSender.propose(
                batchRepository.findAllForUpdate(planned).stream()
                        .filter(batch -> batch.getStatus() == BatchStatus.PLANNED)
                        .toList(),
                caller.id());
        return overview(caller, areaId, week);
    }

    /** Every kitchen of the area with the rules it breaks for this work. */
    @Transactional(readOnly = true)
    public List<KitchenOption> options(AccountView caller, UUID batchId) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        Batch batch = batchRepository.findById(batchId).orElseThrow(AllocationService::unknown);
        MealOffer meal = mealOfferService.asSold(batch.getMealId(), batch.getRecipeVersionId());
        return kitchenLoads.inArea(batch.getAreaId(), batch.getProductionDate()).stream()
                .map(load -> {
                    List<String> broken = new ArrayList<>(load.brokenRules(meal));
                    if (broken.isEmpty() && !load.getKitchen().id().equals(batch.getKitchenId())) {
                        load.lackOfRoom(Map.of(batch.getCategory(), batch.getPortions()))
                                .ifPresent(broken::add);
                    }
                    return new KitchenOption(
                            load.getKitchen().id(), load.getKitchen().name(), Math.max(0, load.free()), broken);
                })
                .toList();
    }

    /**
     * Gives work that is not accepted yet to another kitchen.
     *
     * @param portions how many of them, or null for all
     */
    @Transactional
    public AllocationView move(AccountView caller, UUID batchId, UUID kitchenId, Integer portions, String reason) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        UUID areaId = batchRepository
                .findById(batchId)
                .orElseThrow(AllocationService::unknown)
                .getAreaId();
        kitchenLoads.lockArea(areaId);
        Batch batch = batchRepository.findAllForUpdate(List.of(batchId)).getFirst();
        boolean proposed = batch.getStatus() == BatchStatus.PROPOSED;
        if (!proposed && batch.getStatus() != BatchStatus.PLANNED) {
            throw new BusinessRuleViolationException(
                    "This work is " + batch.getStatus() + ". Only work that nobody has accepted can be moved.");
        }
        if (batch.getKitchenId().equals(kitchenId)) {
            throw new BusinessRuleViolationException("This kitchen already has the work.");
        }
        int wanted = portions == null ? batch.getPortions() : portions;
        if (wanted > batch.getPortions()) {
            throw new InvalidInputException("This batch has only " + batch.getPortions() + " portions.");
        }
        List<UUID> moving;
        if (wanted == batch.getPortions()) {
            moving = withdrawals.release(batch, BatchStatus.CANCELLED, "Moved: " + reason.strip(), caller.id());
        } else {
            List<BatchMeal> part = batchMealRepository
                    .findByBatchIdInAndActiveTrueOrderByCustomerMealId(List.of(batchId))
                    .subList(0, wanted);
            moving = part.stream().map(BatchMeal::getCustomerMealId).toList();
            part.forEach(BatchMeal::end);
            batchMealRepository.flush();
            batch.losePortions(wanted, null);
            if (proposed) {
                mealProgressService.withoutKitchenAgain(moving);
            }
        }
        allocator.assign(mealProgressService.of(moving), areaId, kitchenId, reason.strip(), proposed);
        auditService.record(
                AuditAction.WORK_MOVED,
                caller.id(),
                null,
                "batch",
                batchId,
                Map.of("kitchen", kitchenId.toString(), "portions", String.valueOf(wanted)));
        return overview(caller, areaId, batch.getWeek());
    }

    private static ResourceNotFoundException unknown() {
        return new ResourceNotFoundException("This work does not exist.");
    }

    private static OperatorBatchView toView(Batch batch, String kitchen) {
        return new OperatorBatchView(
                batch.getId(),
                batch.getKitchenId(),
                kitchen,
                batch.getName(),
                batch.getCategory(),
                batch.getServiceDate(),
                batch.getProductionDate(),
                batch.getPortions(),
                batch.getStatus(),
                batch.getWhy(),
                batch.getReason(),
                batch.getRespondBy(),
                batch.getHeldBy() != null);
    }
}
