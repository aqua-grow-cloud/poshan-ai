package com.poshanai.partner.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.market.PostalAddress;
import com.poshanai.partner.CourierAvailabilityService;
import com.poshanai.partner.CourierSlot;
import com.poshanai.partner.HandledAllergen;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.KitchenView;
import com.poshanai.partner.NewKitchen;
import com.poshanai.partner.OrganisationType;
import com.poshanai.partner.OrganisationView;
import com.poshanai.partner.PartnerOrganisationService;
import com.poshanai.platform.ConditionalOnCommercial;
import com.poshanai.servicearea.AreaView;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.DeliveryWindow;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** What an owner sets up: the organisation itself, its kitchens, and when it delivers. */
@RestController
@RequestMapping("/api/v1/organisations")
@ConditionalOnCommercial
@RequiredArgsConstructor
class PartnerSetupController {

    record ApplyRequest(
            @NotBlank @Size(max = 2) String market,
            @NotNull OrganisationType type,
            @NotBlank @Size(max = 100) String name) {}

    record KitchenRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 120) String street,
            @NotBlank @Size(max = 80) String houseNumber,
            @NotBlank @Size(max = 10) String postcode,
            @NotBlank @Size(max = 80) String city,
            @Size(max = 80) @Schema(nullable = true) String region,
            @NotBlank @Size(max = 30) String phone,
            @Size(max = 1000) @Schema(nullable = true) String facilities,
            @NotNull Set<HandledAllergen> allergens) {}

    record AvailabilityRequest(@NotNull @Size(max = 2000) Set<@Valid SlotRequest> slots) {}

    record SlotRequest(
            @NotNull UUID areaId,
            @NotNull DeliveryWindow window,
            @NotNull DayOfWeek weekday) {}

    private final CallerAccounts callerAccounts;
    private final PartnerOrganisationService partnerOrganisationService;
    private final KitchenService kitchenService;
    private final CourierAvailabilityService courierAvailabilityService;
    private final CoverageService coverageService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    OrganisationView applyAsPartner(Authentication authentication, @Valid @RequestBody ApplyRequest request) {
        return partnerOrganisationService.apply(
                callerAccounts.of(authentication), request.market(), request.type(), request.name());
    }

    /** The areas a partner can choose from. */
    @GetMapping("/areas")
    List<AreaView> areasForPartners() {
        return coverageService.areasForPartners();
    }

    @GetMapping("/{organisationId}/kitchens")
    List<KitchenView> myKitchens(Authentication authentication, @PathVariable UUID organisationId) {
        return kitchenService.mine(callerAccounts.of(authentication), organisationId);
    }

    @PostMapping("/{organisationId}/kitchens")
    @ResponseStatus(HttpStatus.CREATED)
    KitchenView createKitchen(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @Valid @RequestBody KitchenRequest request) {
        return kitchenService.create(
                callerAccounts.of(authentication),
                organisationId,
                new NewKitchen(
                        request.name(),
                        new PostalAddress(
                                request.street(),
                                request.houseNumber(),
                                request.postcode(),
                                request.city(),
                                request.region()),
                        request.phone(),
                        request.facilities(),
                        request.allergens()));
    }

    @GetMapping("/{organisationId}/availability")
    List<CourierSlot> myDeliveryTimes(Authentication authentication, @PathVariable UUID organisationId) {
        return courierAvailabilityService.mine(callerAccounts.of(authentication), organisationId);
    }

    @PutMapping("/{organisationId}/availability")
    List<CourierSlot> replaceDeliveryTimes(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @Valid @RequestBody AvailabilityRequest request) {
        return courierAvailabilityService.replace(
                callerAccounts.of(authentication),
                organisationId,
                request.slots().stream()
                        .map(slot -> new CourierSlot(slot.areaId(), slot.window(), slot.weekday()))
                        .collect(Collectors.toSet()));
    }
}
