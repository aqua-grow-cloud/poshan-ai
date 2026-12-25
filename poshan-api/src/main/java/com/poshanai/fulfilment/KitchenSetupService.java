package com.poshanai.fulfilment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.fulfilment.internal.BatchRepository;
import com.poshanai.fulfilment.internal.KitchenSetup;
import com.poshanai.fulfilment.internal.KitchenSetupRepository;
import com.poshanai.identity.AccountView;
import com.poshanai.offering.MealCategory;
import com.poshanai.partner.KitchenAccess;
import com.poshanai.partner.KitchenService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.OperationNotAllowedException;
import com.poshanai.servicearea.WeekClock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The owner says what the kitchen can cook, how much and when. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class KitchenSetupService {

    private final KitchenSetupRepository kitchenSetupRepository;
    private final BatchRepository batchRepository;
    private final KitchenService kitchenService;
    private final WeekClock weekClock;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public KitchenSetupView get(AccountView caller, UUID kitchenId) {
        KitchenAccess access = kitchenService.requireAccess(caller, kitchenId);
        return toView(access, kitchenSetupRepository.findById(kitchenId).orElseGet(() -> new KitchenSetup(kitchenId)));
    }

    /** Refused when less would be left than the kitchen has already accepted: that takes a problem report. */
    @Transactional
    public KitchenSetupView save(AccountView caller, UUID kitchenId, KitchenSetupInput input) {
        KitchenAccess access = kitchenService.requireAccess(caller, kitchenId);
        if (!access.owner()) {
            throw new OperationNotAllowedException("Only an owner of the kitchen can do this.");
        }
        check(input);
        KitchenSetup setup = kitchenSetupRepository.findAllForUpdate(List.of(kitchenId)).stream()
                .findFirst()
                .orElseGet(() -> kitchenSetupRepository.save(new KitchenSetup(kitchenId)));
        setup.write(input);
        for (LocalDate day : daysWithWork(access)) {
            Map<MealCategory, Integer> booked = booked(kitchenId, day);
            int total = booked.values().stream().mapToInt(Integer::intValue).sum();
            if (total > setup.portionsOn(day)) {
                throw new BusinessRuleViolationException("You have already accepted " + total + " portions for " + day
                        + ". Report a problem if you cannot cook them.");
            }
            booked.forEach((category, portions) -> {
                if (setup.limitOf(category).filter(limit -> portions > limit).isPresent()) {
                    throw new BusinessRuleViolationException("You have already accepted " + portions + " portions of "
                            + category + " for " + day + ". Report a problem if you cannot cook them.");
                }
            });
        }
        auditService.recordForOrganisation(
                AuditAction.KITCHEN_SETUP_CHANGED,
                caller.id(),
                access.organisationId(),
                "kitchen",
                kitchenId,
                Map.of("dailyPortions", String.valueOf(input.dailyPortions())));
        return toView(access, setup);
    }

    private static void check(KitchenSetupInput input) {
        if (input.hours().stream().map(OpeningHours::weekday).distinct().count()
                        != input.hours().size()
                || input.categories().stream()
                                .map(CategoryLimit::category)
                                .distinct()
                                .count()
                        != input.categories().size()
                || input.days().stream().map(DayCapacity::day).distinct().count()
                        != input.days().size()) {
            throw new InvalidInputException("Each weekday, category and date can appear only once.");
        }
        if (input.hours().stream().anyMatch(hours -> !hours.opens().isBefore(hours.closes()))) {
            throw new InvalidInputException("A kitchen closes after it opens.");
        }
        if (input.categories().stream()
                .anyMatch(limit -> limit.maxPortions() != null && limit.maxPortions() > input.dailyPortions())) {
            throw new InvalidInputException("The limit of a category cannot be above the daily total.");
        }
    }

    private List<LocalDate> daysWithWork(KitchenAccess access) {
        return batchRepository.findDays(access.kitchenId(), weekClock.today(access.areaId()), BatchStatus.PROMISED);
    }

    private Map<MealCategory, Integer> booked(UUID kitchenId, LocalDate day) {
        Map<MealCategory, Integer> booked = new EnumMap<>(MealCategory.class);
        batchRepository
                .sumPortions(kitchenId, day, BatchStatus.PROMISED)
                .forEach(row -> booked.put((MealCategory) row[0], ((Number) row[1]).intValue()));
        return booked;
    }

    private KitchenSetupView toView(KitchenAccess access, KitchenSetup setup) {
        Map<LocalDate, Integer> booked = new TreeMap<>();
        daysWithWork(access)
                .forEach(day -> booked.put(
                        day,
                        booked(access.kitchenId(), day).values().stream()
                                .mapToInt(Integer::intValue)
                                .sum()));
        return new KitchenSetupView(
                access.kitchenId(),
                setup.getDailyPortions(),
                setup.getHours().stream()
                        .sorted(Comparator.comparing(OpeningHours::weekday))
                        .toList(),
                setup.getCategories().stream()
                        .sorted(Comparator.comparing(CategoryLimit::category))
                        .toList(),
                new TreeSet<>(setup.getCuisines()),
                Set.copyOf(setup.getDiets()),
                setup.getDays().stream()
                        .sorted(Comparator.comparing(DayCapacity::day))
                        .toList(),
                booked);
    }
}
