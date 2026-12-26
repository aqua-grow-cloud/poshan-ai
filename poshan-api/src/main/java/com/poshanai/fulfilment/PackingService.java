package com.poshanai.fulfilment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.IngredientOptionView;
import com.poshanai.customer.DietaryProfileService;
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
import com.poshanai.fulfilment.internal.FulfilmentClock;
import com.poshanai.identity.AccountView;
import com.poshanai.offering.CookingSheet;
import com.poshanai.offering.IngredientNeed;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.ordering.MealStatus;
import com.poshanai.partner.KitchenAccess;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.KitchenView;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.OperationNotAllowedException;
import com.poshanai.platform.ResourceNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Filling, checking and closing boxes. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class PackingService {

    private final KitchenService kitchenService;
    private final BoxRepository boxRepository;
    private final BoxMealRepository boxMealRepository;
    private final BatchRepository batchRepository;
    private final BatchMealRepository batchMealRepository;
    private final BatchLotRepository batchLotRepository;
    private final BatchSheets batchSheets;
    private final DietaryProfileService dietaryProfileService;
    private final MealProgressService mealProgressService;
    private final FulfilmentClock fulfilmentClock;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<BoxView> boxes(AccountView caller, UUID kitchenId, LocalDate productionDate) {
        kitchenService.requireAccess(caller, kitchenId);
        // The database sorts windows by their name, which puts midday before morning.
        List<Box> boxes = boxRepository
                .findByKitchenIdAndServiceDateAndStatusNotOrderByWindowAscCodeAsc(
                        kitchenId, productionDate.plusDays(1), BoxStatus.CANCELLED)
                .stream()
                .sorted(Comparator.comparing(Box::getWindow).thenComparing(Box::getCode))
                .toList();
        Map<UUID, List<BoxMeal>> meals =
                boxMealRepository
                        .findByBoxIdInAndRemovedFalseOrderByCode(
                                boxes.stream().map(Box::getId).toList())
                        .stream()
                        .collect(Collectors.groupingBy(BoxMeal::getBoxId));
        Map<UUID, Batch> batches =
                batchesOf(meals.values().stream().flatMap(List::stream).toList());
        Map<UUID, CookingSheet> sheets = sheets(batches.values());
        return boxes.stream()
                .map(box -> toView(box, meals.getOrDefault(box.getId(), List.of()), batches, sheets))
                .toList();
    }

    @Transactional(readOnly = true)
    public BoxLabel label(AccountView caller, UUID kitchenId, String code) {
        kitchenService.requireAccess(caller, kitchenId);
        Box box = find(kitchenId, code);
        KitchenView kitchen = kitchenService.find(kitchenId).orElseThrow();
        List<BoxMeal> meals = mealsOf(box);
        Map<UUID, Batch> batches = batchesOf(meals);
        LocalDate packedOn = FulfilmentClock.productionDate(box.getServiceDate());
        return new BoxLabel(
                box.getCode(),
                box.getFirstName(),
                kitchen.name(),
                kitchen.address(),
                kitchenService.foodLicenceOf(kitchenId).orElse(null),
                kitchen.allergens(),
                packedOn,
                box.getServiceDate(),
                meals.stream()
                        .map(meal -> {
                            CookingSheet sheet = batchSheets.of(batches.get(meal.getBatchId()));
                            return new LabelMeal(
                                    meal.getCode(),
                                    sheet.name(),
                                    sheet.portionG(),
                                    sheet.needs().stream()
                                            .sorted(Comparator.comparing(IngredientNeed::gramsPerPortion)
                                                    .reversed())
                                            .map(IngredientNeed::name)
                                            .toList(),
                                    sheet.allergens(),
                                    sheet.diets(),
                                    packedOn.plusDays(sheet.useByDays()),
                                    sheet.storage(),
                                    sheet.reheating());
                        })
                        .toList());
    }

    /** One portion goes into the box. A portion that belongs elsewhere is stopped. */
    @Transactional
    public BoxView scan(AccountView caller, UUID kitchenId, String code, String mealCode) {
        requireMayPack(caller, kitchenId);
        Box box = locked(kitchenId, code);
        box.require(BoxStatus.OPEN);
        BoxMeal meal = boxMealRepository
                .findByCode(normal(mealCode))
                .filter(found -> isOfKitchen(found, kitchenId))
                .orElseThrow(() -> new ResourceNotFoundException("This portion does not exist."));
        Batch batch = batchRepository.findById(meal.getBatchId()).orElseThrow();
        if (!meal.getBoxId().equals(box.getId())) {
            refuseWrongPortion(box, batch);
        }
        if (meal.isRemoved()) {
            throw new BusinessRuleViolationException("Stop: this portion was cancelled. Do not pack it.");
        }
        batch.requireFree();
        if (batch.getStatus() != BatchStatus.PREPARED) {
            throw new BusinessRuleViolationException(
                    batch.getName() + " is " + batch.getStatus() + ". Record its temperatures first.");
        }
        meal.packed(clock.instant());
        return view(box);
    }

    /** Closes the box when the checklist holds (BR-24, BR-25). */
    @Transactional
    public BoxView complete(
            AccountView caller, UUID kitchenId, String code, BigDecimal celsius, boolean labelled, boolean sealed) {
        KitchenAccess access = requireMayPack(caller, kitchenId);
        UUID boxId = find(kitchenId, code).getId();
        List<UUID> batchIds = boxMealRepository.findByBoxIdInAndRemovedFalseOrderByCode(List.of(boxId)).stream()
                .map(BoxMeal::getBatchId)
                .distinct()
                .toList();
        Map<UUID, Batch> batches = batchRepository.findAllForUpdate(batchIds).stream()
                .collect(Collectors.toMap(Batch::getId, Function.identity()));
        Box box = boxRepository.findAllForUpdate(List.of(boxId)).getFirst();
        List<BoxMeal> meals = mealsOf(box);
        batches.values().forEach(Batch::requireFree);
        List<String> missing = new ArrayList<>();
        if (!labelled) {
            missing.add("the label");
        }
        if (!sealed) {
            missing.add("the seal");
        }
        meals.stream()
                .filter(meal -> meal.getPackedAt() == null)
                .forEach(meal -> missing.add(batches.get(meal.getBatchId()).getName() + " (" + meal.getCode() + ")"));
        missing.addAll(missingLots(batches.values()));
        if (!missing.isEmpty()) {
            throw new BusinessRuleViolationException("Still missing: " + String.join(", ", missing) + ".");
        }
        for (Batch batch : batches.values()) {
            BatchSheets.temperatureProblem(batchSheets.of(batch), null, celsius).ifPresent(problem -> {
                throw new BusinessRuleViolationException(problem);
            });
        }
        box.pack(celsius, caller.id(), clock.instant());
        box.mustBeChecked(false);
        mealProgressService.packed(
                meals.stream().map(BoxMeal::getCustomerMealId).toList());
        boxMealRepository.flush();
        batches.values().forEach(this::finishIfAllPacked);
        auditService.recordForOrganisation(
                AuditAction.BOX_PACKED,
                caller.id(),
                access.organisationId(),
                "box",
                boxId,
                Map.of("celsius", celsius.toPlainString()));
        return view(box);
    }

    /** A meal of a packed box was stopped. Somebody has opened the box, taken it out and closed it again. */
    @Transactional
    public BoxView confirmRemoval(AccountView caller, UUID kitchenId, String code) {
        KitchenAccess access = requireMayPack(caller, kitchenId);
        Box box = locked(kitchenId, code);
        box.mustBeChecked(false);
        auditService.recordForOrganisation(
                AuditAction.BOX_CHECKED, caller.id(), access.organisationId(), "box", box.getId(), Map.of());
        return view(box);
    }

    private void finishIfAllPacked(Batch batch) {
        Set<UUID> open =
                batchMealRepository.findByBatchIdInAndActiveTrueOrderByCustomerMealId(List.of(batch.getId())).stream()
                        .map(BatchMeal::getCustomerMealId)
                        .collect(Collectors.toSet());
        boolean all = mealProgressService.of(open).stream().allMatch(meal -> meal.status() == MealStatus.PACKED);
        if (batch.getStatus() == BatchStatus.PREPARED && all) {
            batch.packed();
        }
    }

    private List<String> missingLots(Collection<Batch> batches) {
        List<String> missing = new ArrayList<>();
        for (Batch batch : batches) {
            Set<UUID> recorded = batchLotRepository.findByBatchIdInOrderByRecordedAt(List.of(batch.getId())).stream()
                    .map(BatchLot::getIngredientId)
                    .collect(Collectors.toSet());
            batchSheets.of(batch).needs().stream()
                    .filter(need -> !recorded.contains(need.ingredientId()))
                    .forEach(need -> missing.add("the lot of " + need.name() + " in " + batch.getName()));
        }
        return missing;
    }

    private void refuseWrongPortion(Box box, Batch batch) {
        Set<UUID> inMeal = batchSheets.of(batch).needs().stream()
                .map(IngredientNeed::ingredientId)
                .collect(Collectors.toSet());
        List<String> forbidden = dietaryProfileService.of(box.getUserId()).excludedIngredients().stream()
                .filter(ingredient -> inMeal.contains(ingredient.id()))
                .map(IngredientOptionView::name)
                .toList();
        throw new BusinessRuleViolationException(
                forbidden.isEmpty()
                        ? "Stop: this portion belongs in another box."
                        : "Stop: this portion belongs in another box, and it contains " + String.join(", ", forbidden)
                                + ", which this customer must not get.");
    }

    private boolean isOfKitchen(BoxMeal meal, UUID kitchenId) {
        return boxRepository
                .findById(meal.getBoxId())
                .orElseThrow()
                .getKitchenId()
                .equals(kitchenId);
    }

    private KitchenAccess requireMayPack(AccountView caller, UUID kitchenId) {
        KitchenAccess access = kitchenService.requireAccess(caller, kitchenId);
        if (!access.mayHandleFood()) {
            throw new OperationNotAllowedException("Please confirm your hygiene instruction first.");
        }
        return access;
    }

    private Box find(UUID kitchenId, String code) {
        return boxRepository
                .findByCode(normal(code))
                .filter(box -> box.getKitchenId().equals(kitchenId))
                .orElseThrow(() -> new ResourceNotFoundException("This box does not exist."));
    }

    private Box locked(UUID kitchenId, String code) {
        return boxRepository
                .findAllForUpdate(List.of(find(kitchenId, code).getId()))
                .getFirst();
    }

    private static String normal(String code) {
        return code.strip().toUpperCase(Locale.ROOT);
    }

    private List<BoxMeal> mealsOf(Box box) {
        return boxMealRepository.findByBoxIdInAndRemovedFalseOrderByCode(List.of(box.getId()));
    }

    private Map<UUID, Batch> batchesOf(List<BoxMeal> meals) {
        return batchRepository
                .findByIdIn(meals.stream().map(BoxMeal::getBatchId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Batch::getId, Function.identity()));
    }

    private Map<UUID, CookingSheet> sheets(Collection<Batch> batches) {
        return batches.stream().collect(Collectors.toMap(Batch::getId, batchSheets::of));
    }

    private BoxView view(Box box) {
        List<BoxMeal> meals = mealsOf(box);
        Map<UUID, Batch> batches = batchesOf(meals);
        return toView(box, meals, batches, sheets(batches.values()));
    }

    private BoxView toView(Box box, List<BoxMeal> meals, Map<UUID, Batch> batches, Map<UUID, CookingSheet> sheets) {
        return new BoxView(
                box.getCode(),
                box.getFirstName(),
                box.getServiceDate(),
                box.getWindow(),
                fulfilmentClock.pickupAt(box.getAreaId(), box.getWindow(), box.getServiceDate()),
                box.getStatus(),
                box.isNeedsCheck(),
                meals.stream()
                        .map(meal -> {
                            Batch batch = batches.get(meal.getBatchId());
                            return new BoxMealView(
                                    meal.getCode(),
                                    batch.getName(),
                                    batch.getCategory(),
                                    sheets.get(batch.getId()).allergens(),
                                    meal.getPackedAt() != null,
                                    batch.getHeldBy() != null);
                        })
                        .toList());
    }
}
