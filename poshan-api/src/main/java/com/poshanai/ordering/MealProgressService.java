package com.poshanai.ordering;

import com.poshanai.ordering.internal.CustomerMeal;
import com.poshanai.ordering.internal.CustomerMealRepository;
import com.poshanai.ordering.internal.ServiceWeek;
import com.poshanai.ordering.internal.ServiceWeekRepository;
import com.poshanai.payment.MoneyLine;
import com.poshanai.payment.RefundService;
import com.poshanai.platform.Ids;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * How kitchens and delivery report on ordered meals. The only way in which their state changes after the lock. A meal
 * that will not come because of us is refunded here, in the same transaction (BR-38). Checks no permission: the
 * modules that call it know who may do what.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class MealProgressService {

    private static final Set<MealStatus> OPEN = EnumSet.of(
            MealStatus.SCHEDULED,
            MealStatus.ASSIGNED,
            MealStatus.ACCEPTED,
            MealStatus.IN_PREPARATION,
            MealStatus.PACKED,
            MealStatus.OUT_FOR_DELIVERY);

    private final CustomerMealRepository customerMealRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final RefundService refundService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    /** Paid meals of a week that nobody cooks yet. */
    @Transactional(readOnly = true)
    public List<ConfirmedMeal> withoutKitchen(UUID areaId, LocalDate week) {
        return customerMealRepository.findConfirmed(areaId, week, EnumSet.of(MealStatus.SCHEDULED)).stream()
                .map(meal -> toView(meal, week))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ConfirmedMeal> of(Collection<UUID> customerMealIds) {
        Map<UUID, LocalDate> weeks = new HashMap<>();
        return customerMealIds.stream()
                .sorted()
                .flatMap(id -> customerMealRepository.findById(id).stream())
                .map(meal -> toView(
                        meal,
                        weeks.computeIfAbsent(
                                meal.getServiceWeekId(),
                                id -> serviceWeekRepository
                                        .findById(id)
                                        .orElseThrow()
                                        .getWeek())))
                .toList();
    }

    /** Paid meals of a week that are still to be served or already were. */
    @Transactional(readOnly = true)
    public long confirmedPortions(UUID areaId, LocalDate week) {
        return customerMealRepository
                .findConfirmed(
                        areaId,
                        week,
                        Stream.of(MealStatus.values())
                                .filter(MealStatus::isOrdered)
                                .toList())
                .size();
    }

    @Transactional
    public void assigned(Collection<UUID> ids) {
        lock(ids).forEach(meal -> meal.moveTo(MealStatus.ASSIGNED));
    }

    @Transactional
    public void accepted(Collection<UUID> ids, UUID kitchenId) {
        List<CustomerMeal> meals = lock(ids);
        List<CustomerMeal> moved = meals.stream()
                .filter(meal ->
                        meal.getKitchenId() != null && !meal.getKitchenId().equals(kitchenId))
                .toList();
        meals.forEach(meal -> {
            meal.moveTo(MealStatus.ACCEPTED);
            meal.cookedBy(kitchenId);
        });
        perCustomer(
                moved,
                (user, own) ->
                        applicationEventPublisher.publishEvent(new KitchenChanged(Ids.newId(), user, names(own))));
    }

    /** The kitchen said no, did not answer or dropped out. The meal is looking for a kitchen again. */
    @Transactional
    public void withoutKitchenAgain(Collection<UUID> ids) {
        lock(ids).forEach(meal -> meal.moveTo(MealStatus.SCHEDULED));
    }

    @Transactional
    public void inPreparation(Collection<UUID> ids) {
        lock(ids).forEach(meal -> meal.moveTo(MealStatus.IN_PREPARATION));
    }

    @Transactional
    public void packed(Collection<UUID> ids) {
        lock(ids).forEach(meal -> meal.moveTo(MealStatus.PACKED));
    }

    @Transactional
    public void courierFound(Collection<UUID> ids, UUID courierId) {
        lock(ids).forEach(meal -> meal.deliveredBy(courierId));
    }

    /** @param tell false when only the expected time changes */
    @Transactional
    public void outForDelivery(Collection<UUID> ids, OnTheWay trip, boolean tell) {
        List<CustomerMeal> meals = lock(ids);
        meals.forEach(meal -> meal.onTheWay(trip));
        if (!tell) {
            return;
        }
        perCustomer(
                meals,
                (user, own) -> applicationEventPublisher.publishEvent(
                        new MealsOnTheWay(Ids.newId(), user, trip.market(), trip.driver(), trip.expectedAt())));
    }

    @Transactional
    public void delivered(Collection<UUID> ids) {
        List<CustomerMeal> meals = lock(ids);
        meals.forEach(meal -> meal.delivered(clock.instant()));
        perCustomer(
                meals,
                (user, own) ->
                        applicationEventPublisher.publishEvent(new MealsDelivered(Ids.newId(), user, names(own))));
    }

    /** Cooked or on its way, but it does not arrive. */
    @Transactional
    public void failed(Collection<UUID> ids, MealReason reason) {
        stop(ids, MealStatus.FAILED, reason);
    }

    /** Will not be cooked or handed over. Meals that are already finished are left as they are. */
    @Transactional
    public void cancel(Collection<UUID> ids, MealReason reason) {
        stop(ids, MealStatus.CANCELLED, reason);
    }

    /** Every meal from this recipe that has not reached a customer. */
    @Transactional(readOnly = true)
    public Set<UUID> unfinishedOfRecipe(UUID recipeId) {
        return Set.copyOf(customerMealRepository.findIdsOfRecipe(recipeId, EnumSet.complementOf(EnumSet.copyOf(OPEN))));
    }

    private void stop(Collection<UUID> ids, MealStatus target, MealReason reason) {
        List<CustomerMeal> meals = lock(ids).stream()
                .filter(meal -> OPEN.contains(meal.getStatus()))
                .toList();
        Map<UUID, ServiceWeek> weeks = meals.stream()
                .map(CustomerMeal::getServiceWeekId)
                .distinct()
                .collect(Collectors.toMap(
                        Function.identity(),
                        id -> serviceWeekRepository.findById(id).orElseThrow()));
        // Before the state changes: a refund includes the meal's share of the delivery fee.
        if (reason != MealReason.CUSTOMER_ABSENT) {
            meals.stream()
                    .filter(meal -> weeks.get(meal.getServiceWeekId()).getStatus() == WeekStatus.PAID)
                    .forEach(meal -> refund(meal, weeks.get(meal.getServiceWeekId()), reason));
        }
        meals.forEach(meal -> meal.stop(target, reason));
        perCustomer(
                meals,
                (user, own) -> applicationEventPublisher.publishEvent(new MealsCancelled(
                        Ids.newId(),
                        user,
                        own.stream().map(CustomerMeal::getId).collect(Collectors.toSet()),
                        names(own),
                        reason)));
    }

    private void refund(CustomerMeal meal, ServiceWeek week, MealReason reason) {
        List<MoneyLine> lines = new ArrayList<>();
        lines.add(new MoneyLine(
                "Not delivered: " + meal.getName() + ", " + meal.getServiceDate(),
                meal.getPriceCents(),
                meal.getTaxPercent()));
        int feeShare = feeShare(meal, week);
        if (feeShare > 0) {
            lines.add(new MoneyLine("Share of the delivery", feeShare, meal.getTaxPercent()));
        }
        refundService.giveBack(week.getChargeId(), meal.getId(), "Meal not delivered (" + reason + ")", lines);
    }

    /** Rounded up, in favour of the customer. The charge limits the sum of all refunds. */
    private int feeShare(CustomerMeal meal, ServiceWeek week) {
        if (week.getDeliveryFeeCents() == 0) {
            return 0;
        }
        long together =
                customerMealRepository
                        .findByServiceWeekIdOrderByServiceDateAscCategoryAscPortionNoAsc(week.getId())
                        .stream()
                        .filter(other -> other.getStatus() != MealStatus.SKIPPED
                                && other.getServiceDate().equals(meal.getServiceDate())
                                && other.getWindow() == meal.getWindow())
                        .count();
        return (int) Math.ceilDiv(week.getDeliveryFeeCents(), together);
    }

    private List<CustomerMeal> lock(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : customerMealRepository.findAllForUpdate(ids);
    }

    private static void perCustomer(List<CustomerMeal> meals, BiConsumer<UUID, List<CustomerMeal>> action) {
        meals.stream().collect(Collectors.groupingBy(CustomerMeal::getUserId)).forEach(action);
    }

    private static List<String> names(List<CustomerMeal> meals) {
        return meals.stream()
                .sorted(Comparator.comparing(CustomerMeal::getServiceDate).thenComparing(CustomerMeal::getCategory))
                .map(meal -> meal.getName() + ", " + meal.getServiceDate())
                .distinct()
                .toList();
    }

    private static ConfirmedMeal toView(CustomerMeal meal, LocalDate week) {
        return new ConfirmedMeal(
                meal.getId(),
                meal.getUserId(),
                week,
                meal.getServiceDate(),
                meal.getCategory(),
                meal.getWindow(),
                meal.getMealId(),
                meal.getRecipeId(),
                meal.getRecipeVersionId(),
                meal.getName(),
                meal.getStatus(),
                meal.getKitchenId());
    }
}
