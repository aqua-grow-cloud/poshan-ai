package com.poshanai.fulfilment.internal;

import com.poshanai.customer.AddressStore;
import com.poshanai.fulfilment.BoxStatus;
import com.poshanai.servicearea.DeliveryWindow;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.servicearea.WindowTimes;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Groups boxes that share a kitchen and a window, sorted by postcode, into runs that fit the window. */
@Service
@RequiredArgsConstructor
public class RunPlanner {

    private final BoxRepository boxRepository;
    private final DeliveryRunRepository deliveryRunRepository;
    private final DeliveryRepository deliveryRepository;
    private final AddressStore addressStore;
    private final RunLimits runLimits;
    private final FulfilmentClock fulfilmentClock;
    private final WeekClock weekClock;
    private final Clock clock;

    private record Group(UUID kitchenId, LocalDate serviceDate, DeliveryWindow window) {}

    private record Door(Box box, String postcode, String street) {}

    @Transactional
    public void plan(UUID areaId, LocalDate week) {
        List<Box> boxes = boxRepository.findByAreaIdAndWeekAndStatusIn(
                areaId, week, EnumSet.of(BoxStatus.OPEN, BoxStatus.PACKED));
        Set<UUID> planned = deliveryRepository
                .findByBoxIdIn(boxes.stream().map(Box::getId).toList())
                .stream()
                .map(Delivery::getBoxId)
                .collect(Collectors.toSet());
        boxes.stream()
                .filter(box -> !planned.contains(box.getId()))
                .collect(Collectors.groupingBy(
                        box -> new Group(box.getKitchenId(), box.getServiceDate(), box.getWindow())))
                .values()
                .forEach(this::group);
    }

    private void group(List<Box> boxes) {
        Box first = boxes.getFirst();
        WindowTimes times = weekClock.windowTimes(first.getAreaId(), first.getWindow(), first.getServiceDate());
        if (!clock.instant().isBefore(times.to())) {
            return;
        }
        List<Door> doors = boxes.stream()
                .map(box -> addressStore
                        .forWeek(box.getUserId(), box.getWeek())
                        .map(address -> new Door(box, address.postcode(), address.street()))
                        .orElseGet(() -> new Door(box, "", "")))
                .sorted(Comparator.comparing(Door::postcode)
                        .thenComparing(Door::street)
                        .thenComparing(door -> door.box().getId()))
                .toList();
        DeliveryRun run = null;
        int stop = 0;
        for (Door door : doors) {
            if (run == null || stop == runLimits.maxStops(run)) {
                run = deliveryRunRepository.save(new DeliveryRun(
                        door.box(),
                        fulfilmentClock.pickupAt(first.getAreaId(), first.getWindow(), first.getServiceDate()),
                        times));
                stop = 0;
            }
            stop++;
            deliveryRepository.save(new Delivery(door.box().getId(), run.getId(), stop, door.postcode()));
        }
    }
}
