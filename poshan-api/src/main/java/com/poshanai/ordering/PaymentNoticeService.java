package com.poshanai.ordering;

import com.poshanai.ordering.internal.ServiceWeek;
import com.poshanai.ordering.internal.ServiceWeekRepository;
import com.poshanai.ordering.internal.SubscriptionRepository;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notice before an automatic payment. The time counts from when the notice really leaves, so whoever sends it asks for
 * the time to announce, sends it, and says so. Without that last step the week is never charged.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class PaymentNoticeService {

    /** For the way to the customer, so that the notice is not a few seconds short. */
    private static final Duration ON_THE_WAY = Duration.ofMinutes(15);

    private final SubscriptionRepository subscriptionRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final WeekClock weekClock;
    private final Clock clock;

    /** When the week can be charged if the notice leaves now; empty when there is nothing (more) to announce. */
    @Transactional(readOnly = true)
    public Optional<Instant> timeToAnnounce(UUID serviceWeekId) {
        return serviceWeekRepository
                .findById(serviceWeekId)
                .filter(PaymentNoticeService::isWaiting)
                .flatMap(week -> {
                    Instant from = clock.instant()
                            .plus(weekClock.paymentNotice(week.getAreaId()))
                            .plus(ON_THE_WAY)
                            .truncatedTo(ChronoUnit.MINUTES);
                    Instant end =
                            weekClock.deadline(BusinessParameter.PAYMENT_RETRY_END, week.getAreaId(), week.getWeek());
                    return from.isBefore(end) ? Optional.of(from) : Optional.empty();
                });
    }

    @Transactional
    public void announced(UUID serviceWeekId, Instant from) {
        subscriptionRepository.lockByWeek(serviceWeekId);
        serviceWeekRepository
                .findById(serviceWeekId)
                .filter(PaymentNoticeService::isWaiting)
                .ifPresent(week -> week.chargeAnnounced(from));
    }

    private static boolean isWaiting(ServiceWeek week) {
        return week.getStatus() == WeekStatus.LOCKED && week.getChargeFrom() == null;
    }
}
