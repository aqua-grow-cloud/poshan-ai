package com.poshanai.ordering.internal;

import com.poshanai.ordering.PaymentView;
import com.poshanai.ordering.SubscriptionView;
import com.poshanai.ordering.WeekStatus;
import com.poshanai.payment.ChargeService;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.WeekClock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Builds what a customer sees of a subscription. */
@Component
@RequiredArgsConstructor
public class SubscriptionViews {

    private final SubscriptionRepository subscriptionRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final ChargeService chargeService;
    private final WeekClock weekClock;
    private final PaymentHold paymentHold;
    private final CoverageService coverageService;

    @Transactional(readOnly = true)
    public SubscriptionView of(UUID subscriptionId) {
        return of(subscriptionRepository.findById(subscriptionId).orElseThrow());
    }

    @Transactional(readOnly = true)
    public SubscriptionView of(Subscription subscription) {
        List<ServiceWeek> weeks = serviceWeekRepository.findBySubscriptionIdOrderByWeek(subscription.getId());
        PaymentView payment = weeks.stream()
                .filter(week -> week.getChargeId() != null
                        && !week.isPaidFor()
                        && !paymentHold.holds(week)
                        && (week.getStatus() == WeekStatus.LOCKED || week.getStatus() == WeekStatus.OPEN))
                .findFirst()
                .map(week -> chargeService.view(week.getChargeId()))
                .map(charge -> new PaymentView(charge.status(), charge.actionUrl()))
                .orElse(null);
        Optional<ServiceWeek> held = weeks.stream()
                .filter(paymentHold::holds)
                .filter(week -> subscription.runsIn(week.getWeek()))
                .findFirst();
        LocalDate next = held.map(ServiceWeek::getWeek).orElseGet(() -> nextChargedWeek(subscription, weeks));
        return new SubscriptionView(
                subscription.getId(),
                subscription.getContractNo(),
                coverageService.marketOf(subscription.getAreaId()),
                subscription.getPlanId(),
                subscription.getPlanName(),
                subscription.getStatus(),
                new TreeSet<>(subscription.getCategories()),
                new TreeSet<>(subscription.getDays()),
                new TreeSet<>(subscription.getWindows()),
                subscription.getPortions(),
                subscription.getStartWeek(),
                subscription.getEndWeek(),
                subscription.getPauseFrom(),
                subscription.getPauseUntil(),
                next,
                held.map(ServiceWeek::getChargeFrom)
                        .orElseGet(() -> next == null ? null : weekClock.chargeOf(subscription.getAreaId(), next)),
                payment);
    }

    private LocalDate nextChargedWeek(Subscription subscription, List<ServiceWeek> weeks) {
        if (!subscription.getStatus().isRunning()) {
            return null;
        }
        Set<LocalDate> paid = weeks.stream()
                .filter(week -> week.isPaidFor() || week.getStatus() == WeekStatus.CANCELLED)
                .map(ServiceWeek::getWeek)
                .collect(Collectors.toSet());
        LocalDate week = weekClock.firstOpenWeek(subscription.getAreaId());
        LocalDate last = subscription.getEndWeek() != null
                ? subscription.getEndWeek()
                : Stream.of(week, subscription.getStartWeek(), subscription.getPauseUntil())
                        .filter(Objects::nonNull)
                        .max(Comparator.naturalOrder())
                        .orElseThrow()
                        .plusWeeks(paid.size() + 1L);
        for (; week.isBefore(last); week = week.plusWeeks(1)) {
            if (subscription.runsIn(week) && !paid.contains(week)) {
                return week;
            }
        }
        return null;
    }
}
