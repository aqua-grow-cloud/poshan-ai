package com.poshanai.platform;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Delivers saved events again whose listener failed or was cut off by a crash. There is no limit on attempts, so no
 * event is ever dropped. A listener can therefore see the same event twice and must be safe to repeat.
 */
@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class EventRetryJob {

    static final Duration MIN_AGE = Duration.ofMinutes(1);

    private final FailedEventPublications failedEventPublications;

    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    void retryFailed() {
        failedEventPublications.resubmit(ResubmissionOptions.defaults().withMinAge(MIN_AGE));
    }
}
