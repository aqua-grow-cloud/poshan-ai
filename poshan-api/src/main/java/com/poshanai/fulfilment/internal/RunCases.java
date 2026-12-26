package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.CaseKind;
import com.poshanai.partner.KitchenService;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Opens cases about runs. */
@Component
@RequiredArgsConstructor
public class RunCases {

    /** So long before pickup a run without a driver becomes critical. */
    private static final Duration CRITICAL = Duration.ofHours(4);

    private final Cases cases;
    private final RunMeals runMeals;
    private final RunLimits runLimits;
    private final KitchenService kitchenService;
    private final Clock clock;

    public void noCourier(DeliveryRun run, String cause) {
        open(CaseKind.NO_COURIER, run, isCritical(run), cause);
    }

    public boolean isCritical(DeliveryRun run) {
        return !clock.instant().isBefore(run.getPickupAt().minus(CRITICAL));
    }

    public void open(CaseKind kind, DeliveryRun run, boolean critical, String cause) {
        List<Delivery> stops = runMeals.openStops(run.getId());
        if (stops.isEmpty()) {
            return;
        }
        String kitchen = kitchenService.namesOf(List.of(run.getKitchenId())).get(run.getKitchenId());
        cases.open(new NewCase(
                kind,
                kind + "/" + run.getId(),
                run.getAreaId(),
                run.getWeek(),
                run.getKitchenId(),
                critical,
                "Run " + run.getCode() + ", " + (stops.size() == 1 ? "1 box" : stops.size() + " boxes") + " from "
                        + kitchen + ": " + cause,
                kind == CaseKind.DELIVERY_LATE ? run.getWindowTo() : runLimits.latestStart(run, stops.size()),
                runMeals.mealsOf(stops)));
    }
}
