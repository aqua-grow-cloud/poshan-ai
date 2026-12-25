package com.poshanai.fulfilment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.IngredientFactsService;
import com.poshanai.customer.AddressStore;
import com.poshanai.customer.AddressView;
import com.poshanai.fulfilment.internal.Batch;
import com.poshanai.fulfilment.internal.BatchLot;
import com.poshanai.fulfilment.internal.BatchLotRepository;
import com.poshanai.fulfilment.internal.BatchMeal;
import com.poshanai.fulfilment.internal.BatchMealRepository;
import com.poshanai.fulfilment.internal.BatchRepository;
import com.poshanai.fulfilment.internal.BatchSheets;
import com.poshanai.fulfilment.internal.Box;
import com.poshanai.fulfilment.internal.BoxMeal;
import com.poshanai.fulfilment.internal.BoxMealRepository;
import com.poshanai.fulfilment.internal.BoxRepository;
import com.poshanai.fulfilment.internal.Recall;
import com.poshanai.fulfilment.internal.RecallRepository;
import com.poshanai.fulfilment.internal.Withdrawals;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.identity.UserAccountService;
import com.poshanai.offering.IngredientNeed;
import com.poshanai.ordering.ConfirmedMeal;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.ordering.MealReason;
import com.poshanai.ordering.MealStatus;
import com.poshanai.partner.KitchenService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** From a lot to every customer who got it, and from a box back to its suppliers. Only for the recall role. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class TraceService {

    private final BoxRepository boxRepository;
    private final BoxMealRepository boxMealRepository;
    private final BatchRepository batchRepository;
    private final BatchLotRepository batchLotRepository;
    private final BatchMealRepository batchMealRepository;
    private final BatchSheets batchSheets;
    private final RecallRepository recallRepository;
    private final Withdrawals withdrawals;
    private final MealProgressService mealProgressService;
    private final KitchenService kitchenService;
    private final IngredientFactsService ingredientFactsService;
    private final UserAccountService userAccountService;
    private final AddressStore addressStore;
    private final StaffAccessService staffAccessService;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional
    public List<TracedMeal> box(AccountView caller, String code) {
        staffAccessService.require(caller, StaffPermission.RECALL);
        Box box = boxRepository
                .findByCode(code.strip().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResourceNotFoundException("This box does not exist."));
        audit(AuditAction.LOT_TRACED, caller, "box", box.getId(), Map.of());
        return trace(boxMealRepository.findByBoxIdInAndRemovedFalseOrderByCode(List.of(box.getId())));
    }

    /** Looking is recorded too: the answer contains the contact details of customers. */
    @Transactional
    public LotTrace lot(AccountView caller, UUID ingredientId, String lotNo) {
        staffAccessService.require(caller, StaffPermission.RECALL);
        audit(AuditAction.LOT_TRACED, caller, "ingredient", ingredientId, Map.of("lotNo", lotNo.strip()));
        return trace(ingredientId, lotNo.strip());
    }

    /**
     * Stops everything with this lot that has not been handed over, with a refund, forbids its use, and tells everybody
     * who already has it.
     */
    @Transactional
    public LotTrace recall(AccountView caller, UUID ingredientId, String lotNo, String reason) {
        staffAccessService.require(caller, StaffPermission.RECALL);
        String lot = lotNo.strip();
        if (!ingredientFactsService.of(List.of(ingredientId)).containsKey(ingredientId)) {
            throw new ResourceNotFoundException("This ingredient does not exist.");
        }
        if (recallRepository.existsByIngredientIdAndLotNoIgnoreCase(ingredientId, lot)) {
            throw new BusinessRuleViolationException("This lot has already been recalled.");
        }
        Recall recall =
                recallRepository.save(new Recall(ingredientId, lot, reason.strip(), caller.id(), clock.instant()));
        List<ConfirmedMeal> meals = mealProgressService.of(
                batchMealRepository
                        .findByBatchIdInAndActiveTrueOrderByCustomerMealId(batchesWith(ingredientId, lot))
                        .stream()
                        .map(BatchMeal::getCustomerMealId)
                        .toList());
        withdrawals.giveUp(
                meals.stream()
                        .filter(meal -> !meal.status().isFinal())
                        .map(ConfirmedMeal::id)
                        .toList(),
                MealReason.SAFETY);
        meals.stream()
                .filter(meal -> meal.status() == MealStatus.DELIVERED)
                .collect(Collectors.groupingBy(ConfirmedMeal::userId))
                .forEach((userId, own) -> applicationEventPublisher.publishEvent(new RecallIssued(
                        Ids.newId(),
                        userId,
                        own.stream()
                                .map(meal -> meal.name() + ", " + meal.serviceDate())
                                .distinct()
                                .toList(),
                        reason.strip())));
        audit(AuditAction.LOT_RECALLED, caller, "recall", recall.getId(), Map.of("lotNo", lot));
        return trace(ingredientId, lot);
    }

    private LotTrace trace(UUID ingredientId, String lotNo) {
        List<UUID> batchIds = batchesWith(ingredientId, lotNo);
        return new LotTrace(
                recallRepository.existsByIngredientIdAndLotNoIgnoreCase(ingredientId, lotNo),
                trace(boxMealRepository.findByBatchIdIn(batchIds)),
                gaps(ingredientId, batchRepository.findByIdIn(batchIds)));
    }

    private List<UUID> batchesWith(UUID ingredientId, String lotNo) {
        return batchLotRepository.findByIngredientIdAndLotNoIgnoreCase(ingredientId, lotNo).stream()
                .map(BatchLot::getBatchId)
                .distinct()
                .toList();
    }

    private List<String> gaps(UUID ingredientId, List<Batch> affected) {
        List<String> gaps = new ArrayList<>();
        Map<UUID, Set<LocalDate>> days = affected.stream()
                .collect(Collectors.groupingBy(
                        Batch::getKitchenId, Collectors.mapping(Batch::getProductionDate, Collectors.toSet())));
        days.forEach((kitchenId, ofKitchen) -> ofKitchen.stream()
                .flatMap(day ->
                        batchRepository
                                .findWork(kitchenId, day, day, EnumSet.complementOf(EnumSet.of(BatchStatus.ACCEPTED)))
                                .stream())
                .filter(batch -> BatchStatus.PROMISED.contains(batch.getStatus()))
                .filter(batch -> notRecorded(batch).contains(ingredientId))
                .forEach(batch -> gaps.add(batch.getName() + ", cooked on " + batch.getProductionDate() + " by "
                        + kitchenService.namesOf(List.of(kitchenId)).get(kitchenId))));
        return gaps;
    }

    private Set<UUID> notRecorded(Batch batch) {
        Set<UUID> open = batchSheets.of(batch).needs().stream()
                .map(IngredientNeed::ingredientId)
                .collect(Collectors.toSet());
        batchLotRepository
                .findByBatchIdInOrderByRecordedAt(List.of(batch.getId()))
                .forEach(lot -> open.remove(lot.getIngredientId()));
        return open;
    }

    private List<TracedMeal> trace(List<BoxMeal> boxMeals) {
        Map<UUID, Box> boxes =
                boxRepository
                        .findByIdIn(boxMeals.stream().map(BoxMeal::getBoxId).collect(Collectors.toSet()))
                        .stream()
                        .collect(Collectors.toMap(Box::getId, Function.identity()));
        Map<UUID, Batch> batches =
                batchRepository
                        .findByIdIn(boxMeals.stream().map(BoxMeal::getBatchId).collect(Collectors.toSet()))
                        .stream()
                        .collect(Collectors.toMap(Batch::getId, Function.identity()));
        Map<UUID, ConfirmedMeal> meals =
                mealProgressService
                        .of(boxMeals.stream().map(BoxMeal::getCustomerMealId).collect(Collectors.toSet()))
                        .stream()
                        .collect(Collectors.toMap(ConfirmedMeal::id, Function.identity()));
        return boxMeals.stream()
                .map(boxMeal -> toView(
                        boxes.get(boxMeal.getBoxId()),
                        batches.get(boxMeal.getBatchId()),
                        meals.get(boxMeal.getCustomerMealId())))
                .toList();
    }

    private TracedMeal toView(Box box, Batch batch, ConfirmedMeal meal) {
        List<BatchLot> lots = batchLotRepository.findByBatchIdInOrderByRecordedAt(List.of(batch.getId()));
        Set<UUID> missing = notRecorded(batch);
        Map<UUID, String> names = new HashMap<>();
        batchSheets.of(batch).needs().forEach(need -> names.put(need.ingredientId(), need.name()));
        Optional<AccountView> account = userAccountService.findActive(meal.userId());
        Optional<AddressView> address = addressStore.forWeek(meal.userId(), meal.week());
        return new TracedMeal(
                box.getCode(),
                meal.name(),
                meal.serviceDate(),
                kitchenService.namesOf(List.of(batch.getKitchenId())).get(batch.getKitchenId()),
                meal.status(),
                address.map(AddressView::recipientName).orElse(""),
                account.map(AccountView::email).orElse(""),
                address.map(AddressView::phone).orElse(null),
                lots.stream()
                        .map(lot -> new TracedLot(
                                lot.getIngredientId(),
                                names.getOrDefault(lot.getIngredientId(), ""),
                                lot.getSupplier(),
                                lot.getLotNo()))
                        .toList(),
                missing.stream().map(names::get).sorted().toList());
    }

    private void audit(
            AuditAction action, AccountView caller, String targetType, UUID targetId, Map<String, String> metadata) {
        auditService.record(action, caller.id(), null, targetType, targetId, metadata);
    }
}
