package com.poshanai.fulfilment.api;

import com.poshanai.fulfilment.HandoverService;
import com.poshanai.fulfilment.HandoverView;
import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.platform.ConditionalOnCommercial;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The kitchen's side of a handover. */
@RestController
@RequestMapping("/api/v1/kitchens/{kitchenId}/handovers/{runCode}")
@ConditionalOnCommercial
@RequiredArgsConstructor
class HandoverController {

    record GiveOutRequest(@NotBlank @Size(max = 20) String boxCode) {}

    record ConfirmRequest(
            @Min(1) int boxes, @NotNull @DecimalMin("-50") BigDecimal celsius) {}

    private final CallerAccounts callerAccounts;
    private final HandoverService handoverService;

    @GetMapping
    HandoverView handover(Authentication authentication, @PathVariable UUID kitchenId, @PathVariable String runCode) {
        return handoverService.view(callerAccounts.of(authentication), kitchenId, runCode);
    }

    @PostMapping("/boxes")
    HandoverView giveOutBox(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @PathVariable String runCode,
            @Valid @RequestBody GiveOutRequest request) {
        return handoverService.giveOut(callerAccounts.of(authentication), kitchenId, runCode, request.boxCode());
    }

    @PostMapping("/confirmation")
    HandoverView confirmHandover(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @PathVariable String runCode,
            @Valid @RequestBody ConfirmRequest request) {
        return handoverService.confirmByKitchen(
                callerAccounts.of(authentication), kitchenId, runCode, request.boxes(), request.celsius());
    }
}
