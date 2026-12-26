package com.poshanai.payment.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.payment.PartnerRateService;
import com.poshanai.payment.PartnerRateView;
import com.poshanai.payment.RateKind;
import com.poshanai.platform.ConditionalOnCommercial;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@ConditionalOnCommercial
@RequiredArgsConstructor
class PartnerRateController {

    record RateRequest(
            @NotNull RateKind kind,
            @Min(0) @Max(10_000_000) int amountCents,
            @NotNull LocalDate validFrom) {}

    private final CallerAccounts callerAccounts;
    private final PartnerRateService partnerRateService;

    @GetMapping("/organisations/{organisationId}/rates")
    List<PartnerRateView> myRates(Authentication authentication, @PathVariable UUID organisationId) {
        return partnerRateService.mine(callerAccounts.of(authentication), organisationId);
    }

    @GetMapping("/operator/organisations/{organisationId}/rates")
    List<PartnerRateView> partnerRates(Authentication authentication, @PathVariable UUID organisationId) {
        return partnerRateService.forFinance(callerAccounts.of(authentication), organisationId);
    }

    @PostMapping("/operator/organisations/{organisationId}/rates")
    List<PartnerRateView> setPartnerRate(
            Authentication authentication, @PathVariable UUID organisationId, @Valid @RequestBody RateRequest request) {
        return partnerRateService.set(
                callerAccounts.of(authentication),
                organisationId,
                request.kind(),
                request.amountCents(),
                request.validFrom());
    }
}
