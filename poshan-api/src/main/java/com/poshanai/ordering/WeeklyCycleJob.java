package com.poshanai.ordering;

import com.poshanai.platform.ConditionalOnCommercial;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class WeeklyCycleJob {

    private final WeeklyCycle weeklyCycle;

    @Scheduled(
            initialDelayString = "${poshan.commercial.job-delay}",
            fixedDelayString = "${poshan.commercial.job-delay}")
    void run() {
        weeklyCycle.run();
    }
}
