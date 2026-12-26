package com.poshanai.servicearea;

import com.poshanai.market.MarketService;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.servicearea.internal.Area;
import com.poshanai.servicearea.internal.AreaRepository;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import com.poshanai.settings.TimeRange;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The weekly clock of an area. A service week is named by its Monday; its deadlines lie in the week before. All of
 * them are read from the parameters in force on the Monday of that earlier week, so a running week never changes.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class WeekClock {

    private final AreaRepository areaRepository;
    private final SettingsService settingsService;
    private final MarketService marketService;
    private final Clock clock;

    /** When this step of the preparation for a service week happens. */
    @Transactional(readOnly = true)
    public Instant deadline(BusinessParameter step, UUID areaId, LocalDate serviceWeek) {
        LocalDate weekBefore = serviceWeek.minusWeeks(1);
        return settingsService
                .weekMoment(step, areaId, weekBefore)
                .inWeekOf(weekBefore)
                .atZone(zoneOf(areaId))
                .toInstant();
    }

    @Transactional(readOnly = true)
    public Instant lockOf(UUID areaId, LocalDate serviceWeek) {
        return deadline(BusinessParameter.WEEKLY_LOCK, areaId, serviceWeek);
    }

    /** How long before an automatic payment customers there have to be told; zero where no notice is due. */
    @Transactional(readOnly = true)
    public Duration paymentNotice(UUID areaId) {
        return marketService.require(find(areaId).getMarket()).paymentNotice();
    }

    /** The earliest moment at which this week can be charged. */
    @Transactional(readOnly = true)
    public Instant chargeOf(UUID areaId, LocalDate serviceWeek) {
        return lockOf(areaId, serviceWeek).plus(paymentNotice(areaId));
    }

    @Transactional(readOnly = true)
    public boolean isLocked(UUID areaId, LocalDate serviceWeek) {
        return !clock.instant().isBefore(lockOf(areaId, serviceWeek));
    }

    /** The earliest service week that can still be changed. */
    @Transactional(readOnly = true)
    public LocalDate firstOpenWeek(UUID areaId) {
        LocalDate week = mondayOf(today(areaId)).plusWeeks(1);
        while (isLocked(areaId, week)) {
            week = week.plusWeeks(1);
        }
        return week;
    }

    @Transactional(readOnly = true)
    public LocalDate today(UUID areaId) {
        return LocalDate.ofInstant(clock.instant(), zoneOf(areaId));
    }

    /** Start and end of a delivery window for a service day. */
    @Transactional(readOnly = true)
    public WindowTimes windowTimes(UUID areaId, DeliveryWindow window, LocalDate serviceDay) {
        TimeRange hours = settingsService.timeRange(
                window.hours(), areaId, mondayOf(serviceDay).minusWeeks(1));
        ZoneId zone = zoneOf(areaId);
        LocalDate day = window.dayFor(serviceDay);
        return new WindowTimes(
                day.atTime(hours.from()).atZone(zone).toInstant(),
                day.atTime(hours.to()).atZone(zone).toInstant());
    }

    @Transactional(readOnly = true)
    public ZoneId zoneOf(UUID areaId) {
        return find(areaId).zone();
    }

    private Area find(UUID areaId) {
        return areaRepository
                .findById(areaId)
                .orElseThrow(() -> new ResourceNotFoundException("This area does not exist."));
    }

    public static LocalDate mondayOf(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
