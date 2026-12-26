package com.poshanai.ordering.internal;

import com.poshanai.ordering.SubscriptionStatus;
import com.poshanai.ordering.WeekPaymentDue;
import com.poshanai.ordering.WeekStatus;
import com.poshanai.payment.ChargeOrder;
import com.poshanai.payment.ChargeService;
import com.poshanai.payment.MoneyLine;
import com.poshanai.payment.RefundService;
import com.poshanai.platform.Ids;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.WeekClock;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fixes a week at its lock: recipe versions, prices and what is owed. One transaction per week. */
@Service
@RequiredArgsConstructor
public class WeekLocker {

    private final SubscriptionRepository subscriptionRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final CustomerMealRepository customerMealRepository;
    private final WeekPlanner weekPlanner;
    private final WeekRelease weekRelease;
    private final WeekClock weekClock;
    private final CoverageService coverageService;
    private final ChargeService chargeService;
    private final RefundService refundService;
    private final Checkout checkout;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional
    public void lockIfDue(UUID weekId) {
        Subscription subscription = subscriptionRepository.lockByWeek(weekId).orElse(null);
        ServiceWeek week = serviceWeekRepository.findById(weekId).orElse(null);
        if (subscription == null
                || week == null
                || week.getStatus() != WeekStatus.OPEN
                || !weekClock.isLocked(week.getAreaId(), week.getWeek())
                || !hasContract(subscription)) {
            return;
        }
        if (!subscription.runsIn(week.getWeek())) {
            weekRelease.releaseOpen(week, "Week without delivery");
            return;
        }
        if (subscription.getStatus() == SubscriptionStatus.PAST_DUE && !week.isPrepaid()) {
            weekRelease.releaseOpen(week, "Week without payment");
            return;
        }
        if (!week.isPrepaid()) {
            week.useFee(weekPlanner.deliveryFee(week.getAreaId(), week.getWeek()));
        }
        weekPlanner.refresh(subscription, week);
        List<MoneyLine> bill = WeekPlanner.bill(
                customerMealRepository.findByServiceWeekIdOrderByServiceDateAscCategoryAscPortionNoAsc(week.getId()),
                week.getDeliveryFeeCents());
        int total = bill.stream().mapToInt(MoneyLine::amountCents).sum();
        if (week.isPrepaid()) {
            settle(week, bill);
            week.lock(true, clock.instant());
        } else if (total == 0) {
            week.lock(true, clock.instant());
        } else {
            InvoiceAddress invoiceAddress = checkout.invoiceAddress(week.getUserId(), week.getWeek());
            week.owes(chargeService.open(new ChargeOrder(
                    week.getId(),
                    week.getUserId(),
                    coverageService.marketOf(week.getAreaId()),
                    subscription.getPaymentMethod(),
                    invoiceAddress.text(),
                    invoiceAddress.region(),
                    bill)));
            week.lock(false, clock.instant());
            if (!weekClock.paymentNotice(week.getAreaId()).isZero()) {
                applicationEventPublisher.publishEvent(new WeekPaymentDue(
                        Ids.newId(),
                        week.getId(),
                        week.getUserId(),
                        coverageService.marketOf(week.getAreaId()),
                        subscription.getContractNo(),
                        week.getWeek(),
                        total));
            }
        }
    }

    /** The first week was paid before it could be changed. What the customer left out since then goes back. */
    private void settle(ServiceWeek week, List<MoneyLine> bill) {
        Map<BigDecimal, Integer> owed = new TreeMap<>();
        chargeService
                .lines(week.getChargeId())
                .forEach(line -> owed.merge(line.taxPercent(), line.amountCents(), Integer::sum));
        bill.forEach(line -> owed.merge(line.taxPercent(), -line.amountCents(), Integer::sum));
        List<MoneyLine> back = owed.entrySet().stream()
                .filter(part -> part.getValue() > 0)
                .map(part -> new MoneyLine("Meals left out before the lock", part.getValue(), part.getKey()))
                .toList();
        if (!back.isEmpty()) {
            refundService.giveBack(week.getChargeId(), week.getId(), "Meals left out before the lock", back);
        }
    }

    private static boolean hasContract(Subscription subscription) {
        return subscription.getStatus().isRunning() || subscription.getStatus() == SubscriptionStatus.PAST_DUE;
    }
}
