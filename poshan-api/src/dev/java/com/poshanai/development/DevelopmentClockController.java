package com.poshanai.development;

import io.swagger.v3.oas.annotations.Hidden;
import java.time.Instant;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lets browser tests reach the next step of the weekly clock without waiting for it. Only {@code bootRun} loads this
 * source folder; it is not in the jar, so no installation has this address.
 */
@Hidden
@RestController
@RequestMapping("/api/v1/development/clock")
class DevelopmentClockController {

    /** @param at null for the real time */
    record ClockRequest(Instant at) {}

    record ClockView(Instant now) {}

    private final DevelopmentClock developmentClock;

    DevelopmentClockController(DevelopmentClock developmentClock) {
        this.developmentClock = developmentClock;
    }

    @PutMapping
    ClockView move(@RequestBody ClockRequest request) {
        if (request.at() == null) {
            developmentClock.useRealTime();
        } else {
            developmentClock.moveTo(request.at());
        }
        return new ClockView(developmentClock.instant());
    }
}
