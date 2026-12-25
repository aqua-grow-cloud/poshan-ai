package com.poshanai.fulfilment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.IngredientFacts;
import com.poshanai.catalogue.IngredientFactsService;
import com.poshanai.fulfilment.internal.Batch;
import com.poshanai.fulfilment.internal.BatchLot;
import com.poshanai.fulfilment.internal.BatchLotRepository;
import com.poshanai.fulfilment.internal.BatchMeal;
import com.poshanai.fulfilment.internal.BatchMealRepository;
import com.poshanai.fulfilment.internal.BatchRepository;
import com.poshanai.fulfilment.internal.BatchSheets;
import com.poshanai.fulfilment.internal.BatchViews;
import com.poshanai.fulfilment.internal.BoxMealRepository;
import com.poshanai.fulfilment.internal.Boxes;
import com.poshanai.fulfilment.internal.Cases;
import com.poshanai.fulfilment.internal.FulfilmentClock;
import com.poshanai.fulfilment.internal.KitchenLoad;
import com.poshanai.fulfilment.internal.KitchenLoads;
import com.poshanai.fulfilment.internal.KitchenSetupRepository;
import com.poshanai.fulfilment.internal.NewCase;
import com.poshanai.fulfilment.internal.RecallRepository;
import com.poshanai.fulfilment.internal.Withdrawals;
import com.poshanai.fulfilment.internal.WorkCase;
import com.poshanai.identity.AccountView;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.partner.KitchenAccess;
import com.poshanai.partner.KitchenService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.OperationNotAllowedException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.platform.UploadedFiles;
import com.poshanai.servicearea.WeekClock;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What the people in a kitchen do with the work they were asked to do. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class KitchenWorkService {

    private static final Duration SOON = Duration.ofHours(24);

    private final KitchenService kitchenService;
    private final KitchenSetupRepository kitchenSetupRepository;
    private final KitchenLoads kitchenLoads;
    private final BatchRepository batchRepository;
    private final BatchMealRepository batchMealRepository;
    private final BatchLotRepository batchLotRepository;
    private final RecallRepository recallRepository;
    private final BoxMealRepository boxMealRepository;
    private final Boxes boxes;
    private final BatchViews batchViews;
    private final BatchSheets batchSheets;
    private final Withdrawals withdrawals;
    private final Cases cases;
    private final MealProgressService mealProgressService;
    private final IngredientFactsService ingredientFactsService;
    private final FulfilmentClock fulfilmentClock;
    private final WeekClock weekClock;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<KitchenBatchView> proposals(AccountView caller, UUID kitchenId) {
        kitchenService.requireAccess(caller, kitchenId);
        return batchRepository.findByStatusIn(EnumSet.of(BatchStatus.PROPOSED)).stream()
                .filter(batch -> batch.getKitchenId().equals(kitchenId))
                .sorted(Comparator.comparing(Batch::getServiceDate).thenComparing(Batch::getName))
                .map(batchViews::of)
                .toList();
    }

    /** What to cook on these production days. Only accepted work, and only this kitchen's. */
    @Transactional(readOnly = true)
    public List<KitchenBatchView> schedule(AccountView caller, UUID kitchenId, LocalDate from, LocalDate to) {
        kitchenService.requireAccess(caller, kitchenId);
        return work(kitchenId, from, to).stream().map(batchViews::of).toList();
    }

    @Transactional(readOnly = true)
    public List<NeedView> shoppingList(AccountView caller, UUID kitchenId, LocalDate from, LocalDate to) {
        kitchenService.requireAccess(caller, kitchenId);
        Map<UUID, NeedView> total = new HashMap<>();
        work(kitchenId, from, to).stream()
                .flatMap(batch -> batchViews.needs(batch, batchSheets.of(batch)).stream())
                .forEach(need -> total.merge(
                        need.ingredientId(),
                        need,
                        (one, other) -> new NeedView(
                                one.ingredientId(),
                                one.name(),
                                one.grams() + other.grams(),
                                one.gramsWithWaste() + other.gramsWithWaste())));
        return total.values().stream()
                .sorted(Comparator.comparing(NeedView::name))
                .toList();
    }

    /** @param portions fewer than proposed when the kitchen takes only a part; null for all */
    @Transactional
    public KitchenBatchView accept(AccountView caller, UUID kitchenId, UUID batchId, Integer portions) {
        KitchenAccess access = requireMayAccept(caller, kitchenId);
        kitchenSetupRepository.findAllForUpdate(List.of(kitchenId));
        Batch batch = locked(access, batchId);
        batch.requireAnswerable(clock.instant());
        int wanted = portions == null ? batch.getPortions() : portions;
        if (wanted > batch.getPortions()) {
            throw new InvalidInputException("Only " + batch.getPortions() + " portions were proposed.");
        }
        List<BatchMeal> meals = mealsOf(batch);
        List<BatchMeal> refused = meals.subList(wanted, meals.size());
        List<UUID> back = refused.stream().map(BatchMeal::getCustomerMealId).toList();
        refused.forEach(BatchMeal::end);
        batch.losePortions(refused.size(), null);
        mealProgressService.withoutKitchenAgain(back);
        KitchenLoad load = kitchenLoads.of(kitchenId, batch.getProductionDate());
        if (!load.isMayWork()) {
            throw new BusinessRuleViolationException("Your kitchen may not take on work for that day.");
        }
        if (load.lackOfRoom(Map.of()).isPresent()) {
            throw new BusinessRuleViolationException(
                    "This is more than your kitchen can cook on " + batch.getProductionDate() + ".");
        }
        batch.accept(
                caller.id(),
                batchViews
                        .payToday(batch)
                        .orElseThrow(() -> new BusinessRuleViolationException("No pay has been agreed yet.")));
        List<BatchMeal> taken = meals.subList(0, wanted);
        mealProgressService.accepted(
                taken.stream().map(BatchMeal::getCustomerMealId).toList(), kitchenId);
        boxes.place(batch, taken);
        audit(
                AuditAction.WORK_ANSWERED,
                caller,
                access,
                batch,
                Map.of("accepted", String.valueOf(wanted), "refused", String.valueOf(refused.size())));
        return batchViews.of(batch);
    }

    @Transactional
    public void reject(AccountView caller, UUID kitchenId, UUID batchId, String reason) {
        KitchenAccess access = requireMayAccept(caller, kitchenId);
        Batch batch = locked(access, batchId);
        batch.requireAnswerable(clock.instant());
        withdrawals.release(batch, BatchStatus.REJECTED, reason.strip(), caller.id());
        audit(AuditAction.WORK_ANSWERED, caller, access, batch, Map.of("rejected", "true"));
    }

    @Transactional
    public KitchenBatchView start(AccountView caller, UUID kitchenId, UUID batchId) {
        KitchenAccess access = requireMayCook(caller, kitchenId);
        Batch batch = locked(access, batchId);
        batch.requireFree();
        if (weekClock.today(access.areaId()).isBefore(batch.getProductionDate())) {
            throw new BusinessRuleViolationException("This is cooked on " + batch.getProductionDate() + ".");
        }
        batch.start();
        mealProgressService.inPreparation(
                mealsOf(batch).stream().map(BatchMeal::getCustomerMealId).toList());
        audit(AuditAction.WORK_STARTED, caller, access, batch, Map.of());
        return batchViews.of(batch);
    }

    @Transactional
    public KitchenBatchView recordLot(
            AccountView caller, UUID kitchenId, UUID batchId, UUID ingredientId, String supplier, String lotNo) {
        KitchenAccess access = requireMayCook(caller, kitchenId);
        Batch batch = locked(access, batchId);
        if (batch.getStatus() != BatchStatus.IN_PREPARATION && batch.getStatus() != BatchStatus.PREPARED) {
            throw new BusinessRuleViolationException("Lots are recorded while the meal is being cooked.");
        }
        if (batchSheets.of(batch).needs().stream()
                .noneMatch(need -> need.ingredientId().equals(ingredientId))) {
            throw new BusinessRuleViolationException("This ingredient is not part of the recipe.");
        }
        if (recallRepository.existsByIngredientIdAndLotNoIgnoreCase(ingredientId, lotNo.strip())) {
            throw new BusinessRuleViolationException("Stop: this lot has been recalled. Do not use it.");
        }
        batchLotRepository.save(
                new BatchLot(batchId, ingredientId, supplier.strip(), lotNo.strip(), caller.id(), clock.instant()));
        return batchViews.of(batch);
    }

    /** Keeps every measurement. One that is out of range does not let the food go on to packing. */
    @Transactional
    public KitchenBatchView measure(
            AccountView caller, UUID kitchenId, UUID batchId, BigDecimal core, BigDecimal chilled) {
        KitchenAccess access = requireMayCook(caller, kitchenId);
        Batch batch = locked(access, batchId);
        batch.requireFree();
        batch.measured(core, chilled, caller.id(), clock.instant());
        boolean fine = BatchSheets.temperatureProblem(batchSheets.of(batch), core, chilled)
                .isEmpty();
        if (fine) {
            batch.prepared();
        }
        audit(
                AuditAction.WORK_MEASURED,
                caller,
                access,
                batch,
                Map.of(
                        "coreCelsius", core.toPlainString(),
                        "chilledCelsius", chilled.toPlainString(),
                        "inRange", String.valueOf(fine)));
        return batchViews.of(batch);
    }

    /** Staff have seen what changed. */
    @Transactional
    public KitchenBatchView acknowledge(AccountView caller, UUID kitchenId, UUID batchId) {
        KitchenAccess access = kitchenService.requireAccess(caller, kitchenId);
        Batch batch = locked(access, batchId);
        batch.acknowledge();
        return batchViews.of(batch);
    }

    /**
     * Some portions are at risk. They wait for an operator, the others go on. This is also the only way out of work
     * that was accepted (BR-21).
     */
    @Transactional
    public KitchenBatchView reportProblem(
            AccountView caller, UUID kitchenId, UUID batchId, ProblemInput problem, String photoType, byte[] photo) {
        KitchenAccess access = kitchenService.requireAccess(caller, kitchenId);
        Batch batch = locked(access, batchId);
        if (batch.getStatus() != BatchStatus.ACCEPTED && batch.getStatus() != BatchStatus.IN_PREPARATION) {
            throw new BusinessRuleViolationException("A problem can be reported until the meal is cooked.");
        }
        if (batch.getHeldBy() != null) {
            throw new BusinessRuleViolationException("An operator is already looking into this work.");
        }
        if (problem.portions() > batch.getPortions()) {
            throw new InvalidInputException("This batch has only " + batch.getPortions() + " portions.");
        }
        checkSuggestion(batch, problem);
        if (photo != null) {
            UploadedFiles.check(photoType, photo);
        }
        Batch atRisk = problem.portions() == batch.getPortions() ? batch : split(batch, problem.portions());
        Instant readyBy = batchViews.readyBy(atRisk);
        WorkCase opened = cases.open(new NewCase(
                CaseKind.KITCHEN_PROBLEM,
                "KITCHEN_PROBLEM/" + atRisk.getId(),
                atRisk.getAreaId(),
                atRisk.getWeek(),
                kitchenId,
                clock.instant().plus(SOON).isAfter(readyBy),
                problem.reason() + ": " + problem.portions() + " portions of " + atRisk.getName() + " for "
                        + atRisk.getServiceDate() + ". " + problem.note().strip(),
                readyBy,
                mealsOf(atRisk).stream().map(BatchMeal::getCustomerMealId).toList()));
        opened.propose(problem.replaceId(), problem.substituteId());
        opened.attach(photoType, photo);
        atRisk.hold(opened.getId());
        audit(
                AuditAction.KITCHEN_PROBLEM_REPORTED,
                caller,
                access,
                atRisk,
                Map.of("reason", problem.reason().name(), "portions", String.valueOf(problem.portions())));
        return batchViews.of(atRisk);
    }

    private void checkSuggestion(Batch batch, ProblemInput problem) {
        if ((problem.replaceId() == null) != (problem.substituteId() == null)) {
            throw new InvalidInputException("Name both the missing ingredient and what could replace it.");
        }
        if (problem.replaceId() == null) {
            return;
        }
        if (batch.getSubstituteId() != null) {
            throw new BusinessRuleViolationException("An ingredient of this meal has already been replaced.");
        }
        if (batchSheets.of(batch).needs().stream()
                .noneMatch(need -> need.ingredientId().equals(problem.replaceId()))) {
            throw new BusinessRuleViolationException("This ingredient is not part of the recipe.");
        }
        IngredientFacts substitute =
                ingredientFactsService.of(List.of(problem.substituteId())).get(problem.substituteId());
        if (substitute == null || !substitute.published()) {
            throw new BusinessRuleViolationException("This ingredient is not in our checked catalogue.");
        }
    }

    private Batch split(Batch batch, int portions) {
        List<BatchMeal> meals = mealsOf(batch);
        List<BatchMeal> moving = meals.subList(meals.size() - portions, meals.size());
        Batch part = batchRepository.save(batch.split(portions));
        moving.forEach(BatchMeal::end);
        batchMealRepository.flush();
        moving.forEach(meal -> batchMealRepository.save(
                new BatchMeal(part.getId(), meal.getCustomerMealId(), meal.getUserId(), meal.getWindow())));
        boxMealRepository
                .findByCustomerMealIdInAndRemovedFalse(
                        moving.stream().map(BatchMeal::getCustomerMealId).toList())
                .forEach(inBox -> inBox.moveTo(part.getId()));
        batchLotRepository
                .findByBatchIdInOrderByRecordedAt(List.of(batch.getId()))
                .forEach(lot -> batchLotRepository.save(lot.copyTo(part.getId())));
        return part;
    }

    private List<Batch> work(UUID kitchenId, LocalDate from, LocalDate to) {
        if (to.isBefore(from) || to.isAfter(from.plusDays(31))) {
            throw new InvalidInputException("Choose at most one month.");
        }
        return batchRepository.findWork(kitchenId, from, to, BatchStatus.PROMISED);
    }

    private List<BatchMeal> mealsOf(Batch batch) {
        return batchMealRepository.findByBatchIdInAndActiveTrueOrderByCustomerMealId(List.of(batch.getId()));
    }

    /** Another kitchen's work looks like work that does not exist. */
    private Batch locked(KitchenAccess access, UUID batchId) {
        return batchRepository.findAllForUpdate(List.of(batchId)).stream()
                .filter(batch ->
                        batch.getKitchenId().equals(access.kitchenId()) && batch.getStatus() != BatchStatus.PLANNED)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("This work does not exist."));
    }

    private KitchenAccess requireMayAccept(AccountView caller, UUID kitchenId) {
        KitchenAccess access = kitchenService.requireAccess(caller, kitchenId);
        if (!access.mayAcceptWork()) {
            throw new OperationNotAllowedException("The owner has not allowed you to answer proposals.");
        }
        return access;
    }

    private KitchenAccess requireMayCook(AccountView caller, UUID kitchenId) {
        KitchenAccess access = kitchenService.requireAccess(caller, kitchenId);
        if (!access.mayHandleFood()) {
            throw new OperationNotAllowedException("Please confirm your hygiene instruction first.");
        }
        return access;
    }

    private void audit(
            AuditAction action, AccountView caller, KitchenAccess access, Batch batch, Map<String, String> metadata) {
        auditService.recordForOrganisation(
                action, caller.id(), access.organisationId(), "batch", batch.getId(), metadata);
    }
}
