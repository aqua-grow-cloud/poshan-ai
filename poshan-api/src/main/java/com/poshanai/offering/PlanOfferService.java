package com.poshanai.offering;

import com.poshanai.offering.internal.PlanRepository;
import com.poshanai.offering.internal.PlanSlot;
import com.poshanai.offering.internal.PlanVersion;
import com.poshanai.offering.internal.PlanVersionRepository;
import com.poshanai.partner.OrganisationMarketService;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Published plans, for customers who browse and for the module that fills their weeks. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class PlanOfferService {

    private final PlanRepository planRepository;
    private final PlanVersionRepository planVersionRepository;
    private final OrganisationMarketService organisationMarketService;

    /** The version that counts for this service week: the latest released one that has started by then. */
    @Transactional(readOnly = true)
    public Optional<PlanWeek> weekOf(UUID planId, LocalDate serviceWeek) {
        return versionFor(planId, serviceWeek).map(version -> {
            int week = version.weekFor(serviceWeek);
            Map<String, List<PlanSlot>> cells = version.getSlots().stream()
                    .filter(slot -> slot.getWeek() == week)
                    .collect(Collectors.groupingBy(slot -> slot.getWeekday() + "/" + slot.getCategory()));
            return new PlanWeek(
                    planId,
                    version.getId(),
                    organisationMarketService.of(version.getOrganisationId()),
                    version.getName(),
                    Set.copyOf(version.getCategories()),
                    cells.values().stream()
                            .map(slots -> new PlanCell(
                                    slots.getFirst().getWeekday(),
                                    slots.getFirst().getCategory(),
                                    slots.stream()
                                            .sorted(Comparator.comparingInt(PlanSlot::getOption))
                                            .map(PlanSlot::getMealId)
                                            .toList()))
                            .sorted(Comparator.comparing(PlanCell::weekday).thenComparing(PlanCell::category))
                            .toList());
        });
    }

    /** Whether the plan ends before this service week. */
    @Transactional(readOnly = true)
    public boolean isRetiredIn(UUID planId, LocalDate serviceWeek) {
        return planRepository
                .findById(planId)
                .map(plan -> !plan.runsIn(serviceWeek))
                .orElse(true);
    }

    private Optional<PlanVersion> versionFor(UUID planId, LocalDate serviceWeek) {
        if (isRetiredIn(planId, serviceWeek)) {
            return Optional.empty();
        }
        return planVersionRepository.findByPlanIdOrderByVersionNoDesc(planId).stream()
                .filter(version -> version.getReview().getStatus().isReleased()
                        && !version.getFirstWeek().isAfter(serviceWeek))
                .findFirst();
    }
}
