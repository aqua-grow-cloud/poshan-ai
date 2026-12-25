package com.poshanai.fulfilment.internal;

import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** How many stops fit into a run (FR-DEL-005). */
@Component
@RequiredArgsConstructor
public class RunLimits {

    private final SettingsService settingsService;

    public Duration perStop(DeliveryRun run) {
        return Duration.ofMinutes(
                settingsService.number(BusinessParameter.RUN_MINUTES_PER_STOP, run.getAreaId(), run.getServiceDate()));
    }

    public int maxStops(DeliveryRun run) {
        long inWindow = Duration.between(run.getWindowFrom(), run.getWindowTo()).dividedBy(perStop(run));
        int boxes = settingsService.number(BusinessParameter.MAX_BOXES_PER_RUN, run.getAreaId(), run.getServiceDate());
        return (int) Math.clamp(inWindow, 1, boxes);
    }

    /** After this moment the last customer would get the box too late. */
    public Instant latestStart(DeliveryRun run, int stops) {
        return run.getWindowTo().minus(perStop(run).multipliedBy(stops));
    }
}
