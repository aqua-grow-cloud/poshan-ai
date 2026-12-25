package com.poshanai.offering;

import com.poshanai.offering.internal.RecipeVersionRepository;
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

/** Warns an author 30 days before a licence ends. After that day the meal can no longer be sold by itself. */
@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class LicenceExpiryJob {

    private static final int WARN_DAYS = 30;

    private final RecipeVersionRepository recipeVersionRepository;
    private final JobRunner jobRunner;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Scheduled(initialDelay = 6, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    void run() {
        LocalDate today = LocalDate.now(clock);
        jobRunner.runOnce(
                "licence-expiry",
                today.toString(),
                () -> recipeVersionRepository
                        .findPublishedWithLicenceEnding(today, today.plusDays(WARN_DAYS))
                        .forEach(recipe -> {
                            recipe.licenceEndAnnounced();
                            applicationEventPublisher.publishEvent(new LicenceEnding(
                                    Ids.newId(),
                                    recipe.getOrganisationId(),
                                    recipe.getName(),
                                    recipe.getLicenceUntil()));
                        }));
    }
}
