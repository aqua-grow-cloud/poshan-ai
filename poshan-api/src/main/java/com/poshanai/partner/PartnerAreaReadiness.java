package com.poshanai.partner;

import com.poshanai.servicearea.AreaReadiness;
import com.poshanai.servicearea.DeliveryWindow;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Enough kitchens, and for every window of every weekday enough delivery partners (P-18). */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class PartnerAreaReadiness implements AreaReadiness {

    private final KitchenService kitchenService;
    private final PartnerEligibilityService partnerEligibilityService;
    private final CourierAvailabilityService courierAvailabilityService;
    private final SettingsService settingsService;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<String> missingFor(UUID areaId) {
        LocalDate today = LocalDate.now(clock);
        List<String> missing = new ArrayList<>();
        int kitchensNeeded = settingsService.number(BusinessParameter.KITCHENS_TO_OPEN_AREA, areaId, today);
        long kitchens = kitchenService.inArea(areaId).stream()
                .filter(kitchen -> partnerEligibilityService.kitchenMayWork(kitchen.id(), today))
                .count();
        if (kitchens < kitchensNeeded) {
            missing.add(kitchens + " of " + kitchensNeeded + " verified kitchens");
        }
        int couriersNeeded = settingsService.number(BusinessParameter.COURIERS_PER_WINDOW_TO_OPEN_AREA, areaId, today);
        LocalDate nextMonday = WeekClock.mondayOf(today).plusWeeks(1);
        for (DeliveryWindow window : DeliveryWindow.values()) {
            for (int day = 0; day < 7; day++) {
                LocalDate serviceDay = nextMonday.plusDays(day);
                int couriers = courierAvailabilityService
                        .availableFor(areaId, window, serviceDay)
                        .size();
                if (couriers < couriersNeeded) {
                    missing.add(couriers + " of " + couriersNeeded + " delivery partners for " + window + " on "
                            + serviceDay.getDayOfWeek());
                }
            }
        }
        return missing;
    }
}
