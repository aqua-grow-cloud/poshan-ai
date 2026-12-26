package com.poshanai.fulfilment.internal;

import com.poshanai.customer.AddressStore;
import com.poshanai.fulfilment.DeliveryAddress;
import com.poshanai.fulfilment.RunView;
import com.poshanai.fulfilment.StopView;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.KitchenView;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RunViews {

    private final DeliveryRepository deliveryRepository;
    private final BoxRepository boxRepository;
    private final KitchenService kitchenService;
    private final AddressStore addressStore;
    private final SettingsService settingsService;
    private final Clock clock;

    /** @param reader whoever looks at it; only the driver sees addresses */
    public RunView of(DeliveryRun run, UUID reader) {
        KitchenView kitchen = kitchenService.find(run.getKitchenId()).orElseThrow();
        return new RunView(
                run.getId(),
                run.getCode(),
                run.getStatus(),
                kitchen.name(),
                address(kitchen),
                kitchen.phone(),
                run.getTakenOverFrom() != null,
                run.getServiceDate(),
                run.getPickupAt(),
                run.getWindowFrom(),
                run.getWindowTo(),
                run.getDriverId(),
                run.getDriverName(),
                reader.equals(run.getDriverId()),
                run.getPayCents(),
                run.getKitchenConfirmedAt() != null,
                run.getDriverConfirmedAt() != null,
                stops(run, reader.equals(run.getDriverId())));
    }

    /** @param withAddress for the driver */
    public List<StopView> stops(DeliveryRun run, boolean withAddress) {
        List<Delivery> stops = deliveryRepository.findByRunIdOrderByStopNo(run.getId());
        Map<UUID, Box> boxes = boxRepository
                .findByIdIn(stops.stream().map(Delivery::getBoxId).toList())
                .stream()
                .collect(Collectors.toMap(Box::getId, Function.identity()));
        Duration visible = Duration.ofHours(
                settingsService.number(BusinessParameter.ADDRESS_VISIBLE_HOURS, run.getAreaId(), run.getServiceDate()));
        return stops.stream()
                .map(stop -> toView(
                        stop,
                        boxes.get(stop.getBoxId()),
                        withAddress
                                && (stop.getFinishedAt() == null
                                        || clock.instant()
                                                .isBefore(stop.getFinishedAt().plus(visible)))))
                .toList();
    }

    public static String address(KitchenView kitchen) {
        return kitchen.street() + " " + kitchen.houseNumber() + ", " + kitchen.postcode() + " " + kitchen.city();
    }

    private StopView toView(Delivery stop, Box box, boolean withAddress) {
        return new StopView(
                stop.getId(),
                stop.getStopNo(),
                box.getCode(),
                stop.getPostcode(),
                stop.getStatus(),
                stop.getKitchenScannedAt() != null,
                stop.getDriverScannedAt() != null,
                stop.getExpectedAt(),
                stop.getContactedAt(),
                stop.getFinishedAt(),
                stop.getProof(),
                stop.getFailure(),
                stop.getNote(),
                withAddress ? addressOf(box) : null);
    }

    private DeliveryAddress addressOf(Box box) {
        return addressStore
                .forWeek(box.getUserId(), box.getWeek())
                .map(address -> new DeliveryAddress(
                        address.recipientName(),
                        address.street(),
                        address.houseNumber(),
                        address.postcode(),
                        address.city(),
                        address.phone(),
                        address.instructions(),
                        address.unattendedAllowed()))
                .orElse(null);
    }
}
