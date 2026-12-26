package com.poshanai.ordering.internal;

import com.poshanai.ordering.MealProgressService;
import com.poshanai.ordering.MealReason;
import com.poshanai.ordering.MealStatus;
import com.poshanai.ordering.WeekPaid;
import com.poshanai.ordering.WeekPaymentFailed;
import com.poshanai.ordering.WeekStatus;
import com.poshanai.payment.ChargeService;
import com.poshanai.platform.Ids;
import com.poshanai.servicearea.CoverageService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The database halves of collecting money for a week. */
@Service
@RequiredArgsConstructor
public class WeekSteps {

    private final SubscriptionRepository subscriptionRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final CustomerMealRepository customerMealRepository;
    private final ChargeService chargeService;
    private final CoverageService coverageService;
    private final MealProgressService mealProgressService;
    private final ApplicationEventPublisher applicationEventPublisher;

    @Transactional
    public void paid(UUID weekId) {
        ServiceWeek week = locked(weekId);
        if (week.getStatus() != WeekStatus.LOCKED) {
            return;
        }
        week.paid();
        Subscription subscription =
                subscriptionRepository.findById(week.getSubscriptionId()).orElseThrow();
        if (!subscription.runsIn(week.getWeek())) {
            // The contract ended while the payment was under way: the money goes straight back.
            mealProgressService.cancel(
                    customerMealRepository
                            .findByServiceWeekIdOrderByServiceDateAscCategoryAscPortionNoAsc(weekId)
                            .stream()
                            .filter(meal -> meal.getStatus() == MealStatus.SCHEDULED)
                            .map(CustomerMeal::getId)
                            .toList(),
                    MealReason.ENDED);
        }
        applicationEventPublisher.publishEvent(new WeekPaid(
                Ids.newId(),
                week.getUserId(),
                coverageService.marketOf(week.getAreaId()),
                week.getWeek(),
                chargeService.view(week.getChargeId()).amountCents()));
    }

    /** The money never came: the meals of this week are not cooked, and no other week is charged. */
    @Transactional
    public void unpaid(UUID weekId) {
        ServiceWeek week = locked(weekId);
        if (week.getStatus() != WeekStatus.LOCKED) {
            return;
        }
        week.unpaid();
        customerMealRepository.findByServiceWeekIdOrderByServiceDateAscCategoryAscPortionNoAsc(weekId).stream()
                .filter(meal -> meal.getStatus() == MealStatus.SCHEDULED)
                .forEach(meal -> meal.stop(MealStatus.CANCELLED, MealReason.NOT_PAID));
        Subscription subscription =
                subscriptionRepository.findById(week.getSubscriptionId()).orElseThrow();
        if (subscription.getStatus().isRunning()) {
            subscription.unpaid();
        }
        applicationEventPublisher.publishEvent(
                new WeekPaymentFailed(Ids.newId(), week.getUserId(), week.getWeek(), true));
    }

    @Transactional
    public void announceDecline(UUID weekId) {
        ServiceWeek week = locked(weekId);
        if (week.getStatus() == WeekStatus.LOCKED && !week.isDeclineAnnounced()) {
            week.declineAnnounced();
            applicationEventPublisher.publishEvent(
                    new WeekPaymentFailed(Ids.newId(), week.getUserId(), week.getWeek(), false));
        }
    }

    /** The week as it is once nobody else works on this subscription. */
    private ServiceWeek locked(UUID weekId) {
        subscriptionRepository.lockByWeek(weekId);
        return serviceWeekRepository.findById(weekId).orElseThrow();
    }
}
