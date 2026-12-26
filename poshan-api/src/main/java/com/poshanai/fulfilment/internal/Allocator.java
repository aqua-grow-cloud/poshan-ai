package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.CaseKind;
import com.poshanai.fulfilment.KitchenOption;
import com.poshanai.offering.MealCategory;
import com.poshanai.offering.MealOffer;
import com.poshanai.offering.MealOfferService;
import com.poshanai.ordering.ConfirmedMeal;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds a kitchen for every paid meal. Meals of one customer for one day stay together if any kitchen can cook them
 * all (BR-19). Among the kitchens that break no hard rule, the one with the largest free share is chosen.
 */
@Service
@RequiredArgsConstructor
public class Allocator {

    private final MealProgressService mealProgressService;
    private final MealOfferService mealOfferService;
    private final BatchRepository batchRepository;
    private final BatchMealRepository batchMealRepository;
    private final KitchenLoads kitchenLoads;
    private final WorkSender workSender;
    private final Cases cases;
    private final FulfilmentClock fulfilmentClock;
    private final Clock clock;

    private record BatchKey(UUID kitchenId, UUID mealId, UUID recipeVersionId, LocalDate serviceDate, boolean again) {}

    private record Choice(KitchenLoad load, String why) {}

    @Transactional
    public void allocate(UUID areaId, LocalDate week) {
        if (waiting(areaId, week).isEmpty()) {
            return;
        }
        kitchenLoads.lockArea(areaId);
        // Read again: somebody else may have placed them while we waited for the lock.
        List<ConfirmedMeal> waiting = waiting(areaId, week);
        Map<UUID, Set<UUID>> asked = askedBefore(waiting);
        Map<UUID, MealOffer> offers = offers(waiting);
        Map<BatchKey, List<ConfirmedMeal>> placed = new LinkedHashMap<>();
        Map<BatchKey, String> why = new HashMap<>();
        List<ConfirmedMeal> left = new ArrayList<>();
        Map<LocalDate, List<KitchenLoad>> loads = new HashMap<>();
        waiting.stream()
                .collect(Collectors.groupingBy(
                        ConfirmedMeal::serviceDate,
                        TreeMap::new,
                        Collectors.groupingBy(ConfirmedMeal::userId, TreeMap::new, Collectors.toList())))
                .forEach((date, customers) -> {
                    List<KitchenLoad> kitchens = kitchenLoads.inArea(areaId, FulfilmentClock.productionDate(date));
                    loads.put(date, kitchens);
                    for (List<ConfirmedMeal> together : customers.values()) {
                        Optional<Choice> one = choose(together, kitchens, offers, asked);
                        for (ConfirmedMeal meal : together) {
                            Optional<Choice> choice =
                                    one.isPresent() ? one : choose(List.of(meal), kitchens, offers, asked);
                            if (choice.isEmpty()) {
                                left.add(meal);
                                continue;
                            }
                            KitchenLoad load = choice.get().load();
                            load.take(meal.category(), 1);
                            BatchKey key = new BatchKey(
                                    load.getKitchen().id(),
                                    meal.mealId(),
                                    meal.recipeVersionId(),
                                    date,
                                    asked.containsKey(meal.id()));
                            placed.computeIfAbsent(key, unused -> new ArrayList<>())
                                    .add(meal);
                            why.putIfAbsent(key, choice.get().why());
                        }
                    }
                });
        List<Batch> urgent = new ArrayList<>();
        placed.forEach((key, meals) -> {
            Batch batch = create(areaId, key.kitchenId(), meals, why.get(key));
            if (key.again()) {
                urgent.add(batch);
            }
        });
        // The first round waits for the operator; work that came back is offered on at once.
        workSender.propose(urgent, null);
        left.stream()
                .collect(Collectors.groupingBy(meal -> meal.mealId() + "/" + meal.serviceDate()))
                .forEach((key, meals) ->
                        openCase(areaId, key, meals, loads.get(meals.getFirst().serviceDate()), offers, asked));
    }

    /** An operator's choice. The hard rules hold for it too. */
    @Transactional
    public List<Batch> assign(List<ConfirmedMeal> meals, UUID areaId, UUID kitchenId, String reason, boolean propose) {
        Map<UUID, MealOffer> offers = offers(meals);
        Map<LocalDate, List<ConfirmedMeal>> byDate = meals.stream()
                .collect(Collectors.groupingBy(ConfirmedMeal::serviceDate, TreeMap::new, Collectors.toList()));
        List<Batch> batches = new ArrayList<>();
        byDate.forEach((date, ofDay) -> {
            KitchenLoad load = kitchenLoads.inArea(areaId, FulfilmentClock.productionDate(date)).stream()
                    .filter(other -> other.getKitchen().id().equals(kitchenId))
                    .findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("This kitchen does not exist in this area."));
            List<String> broken = obstacles(load, ofDay, offers);
            if (!broken.isEmpty()) {
                throw new BusinessRuleViolationException(
                        load.getKitchen().name() + " " + String.join(", ", broken) + ".");
            }
            ofDay.stream()
                    .collect(Collectors.groupingBy(meal -> meal.mealId() + "/" + meal.recipeVersionId()))
                    .values()
                    .forEach(same -> batches.add(create(areaId, kitchenId, same, "Chosen by an operator: " + reason)));
        });
        if (propose) {
            workSender.propose(batches, null);
        }
        return batches;
    }

    /** Every kitchen of the area, with what speaks against giving it all of these meals. */
    public List<KitchenOption> options(List<ConfirmedMeal> meals, UUID areaId) {
        Map<UUID, MealOffer> offers = offers(meals);
        Map<UUID, KitchenOption> options = new LinkedHashMap<>();
        meals.stream()
                .collect(Collectors.groupingBy(ConfirmedMeal::serviceDate, TreeMap::new, Collectors.toList()))
                .forEach((date, ofDay) -> kitchenLoads
                        .inArea(areaId, FulfilmentClock.productionDate(date))
                        .forEach(load -> options.merge(
                                load.getKitchen().id(),
                                new KitchenOption(
                                        load.getKitchen().id(),
                                        load.getKitchen().name(),
                                        Math.max(0, load.free()),
                                        obstacles(load, ofDay, offers)),
                                Allocator::both)));
        return List.copyOf(options.values());
    }

    private static KitchenOption both(KitchenOption one, KitchenOption other) {
        return new KitchenOption(
                one.kitchenId(),
                one.name(),
                Math.min(one.freePortions(), other.freePortions()),
                Stream.concat(one.brokenRules().stream(), other.brokenRules().stream())
                        .distinct()
                        .toList());
    }

    private static List<String> obstacles(KitchenLoad load, List<ConfirmedMeal> ofDay, Map<UUID, MealOffer> offers) {
        List<String> broken = ofDay.stream()
                .map(ConfirmedMeal::mealId)
                .distinct()
                .flatMap(mealId -> load.brokenRules(offers.get(mealId)).stream())
                .distinct()
                .collect(Collectors.toCollection(ArrayList::new));
        if (broken.isEmpty()) {
            load.lackOfRoom(categories(ofDay)).ifPresent(broken::add);
        }
        return broken;
    }

    /** Paid meals that nobody cooks and that can still be saved. */
    @Transactional(readOnly = true)
    public List<ConfirmedMeal> waiting(UUID areaId, LocalDate week) {
        List<ConfirmedMeal> open = mealProgressService.withoutKitchen(areaId, week);
        Set<UUID> placed =
                batchMealRepository
                        .findByCustomerMealIdInAndActiveTrue(
                                open.stream().map(ConfirmedMeal::id).toList())
                        .stream()
                        .map(BatchMeal::getCustomerMealId)
                        .collect(Collectors.toSet());
        return open.stream()
                .filter(meal ->
                        !placed.contains(meal.id()) && clock.instant().isBefore(fulfilmentClock.giveUpAt(areaId, meal)))
                .toList();
    }

    private Batch create(UUID areaId, UUID kitchenId, List<ConfirmedMeal> meals, String why) {
        Batch batch = batchRepository.save(new Batch(areaId, kitchenId, meals.getFirst(), meals.size(), why));
        meals.forEach(meal ->
                batchMealRepository.save(new BatchMeal(batch.getId(), meal.id(), meal.userId(), meal.window())));
        return batch;
    }

    private static Optional<Choice> choose(
            List<ConfirmedMeal> meals,
            List<KitchenLoad> kitchens,
            Map<UUID, MealOffer> offers,
            Map<UUID, Set<UUID>> asked) {
        Map<MealCategory, Integer> wanted = categories(meals);
        return kitchens.stream()
                .filter(load -> meals.stream()
                        .allMatch(meal -> !wasAsked(load, meal, asked)
                                && load.brokenRules(offers.get(meal.mealId())).isEmpty()))
                .filter(load -> load.lackOfRoom(wanted).isEmpty())
                .max(Comparator.<KitchenLoad>comparingDouble(load -> (double) load.free() / load.getUsable())
                        .thenComparing(load -> load.getKitchen().id()))
                .map(load -> new Choice(
                        load,
                        "Breaks no rule and has the largest free share of that day: " + load.free() + " of "
                                + load.getUsable() + " portions."));
    }

    private void openCase(
            UUID areaId,
            String key,
            List<ConfirmedMeal> meals,
            List<KitchenLoad> kitchens,
            Map<UUID, MealOffer> offers,
            Map<UUID, Set<UUID>> asked) {
        ConfirmedMeal first = meals.getFirst();
        List<String> failed = new ArrayList<>();
        for (KitchenLoad load : kitchens) {
            List<String> broken = new ArrayList<>(load.brokenRules(offers.get(first.mealId())));
            if (broken.isEmpty()) {
                load.lackOfRoom(categories(meals)).ifPresent(broken::add);
            }
            if (broken.isEmpty() && meals.stream().anyMatch(meal -> wasAsked(load, meal, asked))) {
                broken.add("was asked before and did not take it");
            }
            failed.add(load.getKitchen().name() + " " + String.join(", ", broken));
        }
        cases.open(new NewCase(
                CaseKind.NO_KITCHEN,
                "NO_KITCHEN/" + key,
                areaId,
                first.week(),
                null,
                meals.stream().anyMatch(meal -> meal.kitchenId() != null),
                "No kitchen for " + first.name() + " on " + first.serviceDate() + ". "
                        + (failed.isEmpty() ? "There is no kitchen in this area" : String.join("; ", failed)) + ".",
                meals.stream()
                        .map(meal -> fulfilmentClock.giveUpAt(areaId, meal))
                        .min(Comparator.naturalOrder())
                        .orElseThrow(),
                meals.stream().map(ConfirmedMeal::id).toList()));
    }

    private Map<UUID, Set<UUID>> askedBefore(List<ConfirmedMeal> meals) {
        Map<UUID, Set<UUID>> asked = new HashMap<>();
        batchMealRepository
                .findAsked(meals.stream().map(ConfirmedMeal::id).toList())
                .forEach(row -> asked.computeIfAbsent((UUID) row[0], unused -> new HashSet<>())
                        .add((UUID) row[1]));
        return asked;
    }

    private Map<UUID, MealOffer> offers(List<ConfirmedMeal> meals) {
        Map<UUID, MealOffer> offers = new HashMap<>();
        meals.forEach(meal ->
                offers.computeIfAbsent(meal.mealId(), id -> mealOfferService.asSold(id, meal.recipeVersionId())));
        return offers;
    }

    private static boolean wasAsked(KitchenLoad load, ConfirmedMeal meal, Map<UUID, Set<UUID>> asked) {
        return asked.getOrDefault(meal.id(), Set.of())
                .contains(load.getKitchen().id());
    }

    private static Map<MealCategory, Integer> categories(List<ConfirmedMeal> meals) {
        Map<MealCategory, Integer> categories = new EnumMap<>(MealCategory.class);
        meals.forEach(meal -> categories.merge(meal.category(), 1, Integer::sum));
        return categories;
    }
}
