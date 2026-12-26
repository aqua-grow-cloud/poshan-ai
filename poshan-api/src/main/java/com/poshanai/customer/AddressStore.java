package com.poshanai.customer;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.customer.internal.DeliveryAddress;
import com.poshanai.customer.internal.DeliveryAddressRepository;
import com.poshanai.market.MarketService;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.CoverageView;
import com.poshanai.servicearea.WeekClock;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The database half of saving an address, and the address of a given week for the modules that need it. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AddressStore {

    private final DeliveryAddressRepository deliveryAddressRepository;
    private final CoverageService coverageService;
    private final MarketService marketService;
    private final WeekClock weekClock;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<AddressView> of(UUID userId) {
        List<DeliveryAddress> all = deliveryAddressRepository.findByUserIdOrderByValidFromWeek(userId);
        LocalDate thisWeek = WeekClock.mondayOf(LocalDate.now(clock));
        LocalDate current = all.stream()
                .map(DeliveryAddress::getValidFromWeek)
                .filter(week -> !week.isAfter(thisWeek))
                .reduce((earlier, later) -> later)
                .orElse(LocalDate.MIN);
        return all.stream()
                .filter(address -> !address.getValidFromWeek().isBefore(current))
                .map(this::toView)
                .toList();
    }

    /** The first address counts at once; a later one from the first week that is not locked. */
    @Transactional
    AddressView save(UUID userId, AddressInput input, CoverageView coverage, Coordinates coordinates) {
        LocalDate week = firstWeekFor(userId, coverage);
        DeliveryAddress address = deliveryAddressRepository
                .findByUserIdAndValidFromWeek(userId, week)
                .orElseGet(() -> new DeliveryAddress(userId, week, clock.instant()));
        address.write(input, coordinates, clock.instant());
        DeliveryAddress saved = deliveryAddressRepository.save(address);
        auditService.record(
                AuditAction.ADDRESS_SAVED,
                userId,
                null,
                "delivery_address",
                saved.getId(),
                Map.of("validFromWeek", week.toString()));
        return toView(saved);
    }

    /** Where to deliver in this service week, if the customer has an address for it. */
    @Transactional(readOnly = true)
    public Optional<AddressView> forWeek(UUID userId, LocalDate week) {
        return deliveryAddressRepository
                .findFirstByUserIdAndValidFromWeekLessThanEqualOrderByValidFromWeekDesc(userId, week)
                .map(this::toView);
    }

    private LocalDate firstWeekFor(UUID userId, CoverageView newCoverage) {
        LocalDate thisWeek = WeekClock.mondayOf(LocalDate.now(clock));
        List<DeliveryAddress> earlier = deliveryAddressRepository.findByUserIdOrderByValidFromWeek(userId);
        if (earlier.isEmpty()) {
            return thisWeek;
        }
        // The week is locked by the clock of the area we deliver to now, not of the one the customer moves to.
        return coverageService
                .areaOf(earlier.getLast().getMarket(), earlier.getLast().getPostcode())
                .or(() -> Optional.ofNullable(newCoverage.areaId()))
                .map(weekClock::firstOpenWeek)
                .orElse(thisWeek);
    }

    private AddressView toView(DeliveryAddress address) {
        return new AddressView(
                address.getMarket(),
                address.getRecipientName(),
                address.getStreet(),
                address.getHouseNumber(),
                address.getPostcode(),
                address.getCity(),
                address.getRegion(),
                marketService.require(address.getMarket()).lines(address.place()),
                address.getPhone(),
                address.getInstructions(),
                address.isUnattendedAllowed(),
                address.isVerified(),
                coverageService
                        .check(address.getMarket(), address.getPostcode())
                        .covered(),
                address.getValidFromWeek());
    }
}
