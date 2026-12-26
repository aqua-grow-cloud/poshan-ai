package com.poshanai.ordering;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.ordering.internal.CustomerMeal;
import com.poshanai.ordering.internal.CustomerMealRepository;
import com.poshanai.ordering.internal.MealCount;
import com.poshanai.partner.KitchenService;
import com.poshanai.platform.InvalidInputException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What became of the paid meals, day by day (FR-RPT-001). */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class MealFiguresService {

    private static final int MAX_DAYS = 31;

    private final CustomerMealRepository customerMealRepository;
    private final KitchenService kitchenService;
    private final StaffAccessService staffAccessService;

    private record Group(LocalDate day, UUID kitchenId) {}

    @Transactional(readOnly = true)
    public List<MealFigures> ofDays(AccountView caller, UUID areaId, LocalDate from, LocalDate to) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        if (to.isBefore(from) || !to.isBefore(from.plusDays(MAX_DAYS))) {
            throw new InvalidInputException("Choose between 1 and " + MAX_DAYS + " days.");
        }
        List<MealCount> counts = customerMealRepository.countPaid(areaId, from, to);
        Map<UUID, String> names = kitchenNames(counts.stream().map(MealCount::kitchenId));
        return counts.stream()
                .collect(Collectors.groupingBy(
                        count -> new Group(count.day(), count.kitchenId()), LinkedHashMap::new, Collectors.toList()))
                .entrySet()
                .stream()
                .map(group -> figures(group.getKey(), names, group.getValue()))
                .toList();
    }

    /** The records behind the figures of one day. */
    @Transactional(readOnly = true)
    public List<MealRecordView> mealsOf(AccountView caller, UUID areaId, LocalDate day) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        List<CustomerMeal> meals = customerMealRepository.findPaid(areaId, day);
        Map<UUID, String> names = kitchenNames(meals.stream().map(CustomerMeal::getKitchenId));
        return meals.stream()
                .map(meal -> new MealRecordView(
                        meal.getId(),
                        meal.getName(),
                        meal.getCategory(),
                        meal.getWindow(),
                        meal.getKitchenId(),
                        nameOf(meal.getKitchenId(), names),
                        meal.getStatus(),
                        meal.getReason()))
                .toList();
    }

    private Map<UUID, String> kitchenNames(Stream<UUID> kitchenIds) {
        return kitchenService.namesOf(kitchenIds.filter(Objects::nonNull).collect(Collectors.toSet()));
    }

    private static String nameOf(UUID kitchenId, Map<UUID, String> names) {
        return kitchenId == null ? null : names.get(kitchenId);
    }

    private static MealFigures figures(Group group, Map<UUID, String> names, List<MealCount> counts) {
        return new MealFigures(
                group.day(),
                group.kitchenId(),
                nameOf(group.kitchenId(), names),
                counts.stream().mapToLong(MealCount::meals).sum(),
                sum(counts, MealStatus.SCHEDULED, MealStatus.ASSIGNED),
                sum(counts, MealStatus.ACCEPTED, MealStatus.IN_PREPARATION),
                sum(counts, MealStatus.PACKED),
                sum(counts, MealStatus.OUT_FOR_DELIVERY),
                sum(counts, MealStatus.DELIVERED),
                sum(counts, MealStatus.FAILED),
                sum(counts, MealStatus.CANCELLED));
    }

    private static long sum(List<MealCount> counts, MealStatus... statuses) {
        return counts.stream()
                .filter(count -> Arrays.asList(statuses).contains(count.status()))
                .mapToLong(MealCount::meals)
                .sum();
    }
}
