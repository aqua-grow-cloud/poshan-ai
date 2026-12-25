package com.poshanai.fulfilment;

import com.poshanai.platform.ConditionalOnCommercial;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class FulfilmentJob {

    private final FulfilmentCycle fulfilmentCycle;

    @Scheduled(
            initialDelayString = "${poshan.commercial.job-delay}",
            fixedDelayString = "${poshan.commercial.job-delay}")
    void run() {
        fulfilmentCycle.run();
    }
}
