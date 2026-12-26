package com.poshanai.development;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/** The real time, or a time some way off that runs on from there. */
@Component
@Primary
class DevelopmentClock extends Clock {

    private volatile Duration ahead = Duration.ZERO;

    void moveTo(Instant instant) {
        ahead = Duration.between(Instant.now(), instant);
    }

    void useRealTime() {
        ahead = Duration.ZERO;
    }

    @Override
    public Instant instant() {
        return Instant.now().plus(ahead);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.offset(Clock.system(zone), ahead);
    }
}
