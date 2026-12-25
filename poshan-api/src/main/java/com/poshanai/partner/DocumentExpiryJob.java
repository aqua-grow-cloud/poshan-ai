package com.poshanai.partner;

import com.poshanai.partner.internal.PartnerDocument;
import com.poshanai.partner.internal.PartnerDocumentRepository;
import com.poshanai.partner.internal.VerificationRepository;
import com.poshanai.platform.ConditionalOnCommercial;
import com.poshanai.platform.Ids;
import com.poshanai.platform.JobRunner;
import java.time.Clock;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Warns 30 and 7 days before a document ends. Each warning is noted on the document, so a missed day loses none. */
@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class DocumentExpiryJob {

    private static final int[] WARN_DAYS = {7, 30};

    private final PartnerDocumentRepository partnerDocumentRepository;
    private final VerificationRepository verificationRepository;
    private final JobRunner jobRunner;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Scheduled(initialDelay = 5, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    void run() {
        LocalDate today = LocalDate.now(clock);
        jobRunner.runOnce("document-expiry", today.toString(), () -> warn(today));
    }

    void warn(LocalDate today) {
        for (PartnerDocument document : partnerDocumentRepository.findPassedEndingBetween(today, today.plusDays(30))) {
            for (int days : WARN_DAYS) {
                boolean due = !document.getValidUntil().isAfter(today.plusDays(days));
                boolean warnedAlready = document.getWarnedDays() != null && document.getWarnedDays() <= days;
                if (due && !warnedAlready) {
                    document.warned(days);
                    verificationRepository
                            .findById(document.getVerificationId())
                            .ifPresent(verification -> applicationEventPublisher.publishEvent(new DocumentExpiring(
                                    Ids.newId(),
                                    verification.getOrganisationId(),
                                    document.getType(),
                                    document.getValidUntil())));
                    break;
                }
            }
        }
    }
}
