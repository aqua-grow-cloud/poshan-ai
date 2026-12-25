package com.poshanai.payment;

import com.poshanai.platform.ConditionalOnCommercial;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class RefundJob {

    private final RefundService refundService;

    @Scheduled(
            initialDelayString = "${poshan.commercial.job-delay}",
            fixedDelayString = "${poshan.commercial.job-delay}")
    void run() {
        refundService.payOut();
    }
}
