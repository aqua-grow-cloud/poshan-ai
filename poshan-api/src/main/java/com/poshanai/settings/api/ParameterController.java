package com.poshanai.settings.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.platform.ConditionalOnCommercial;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.ParameterAdministrationService;
import com.poshanai.settings.ParameterChangeView;
import com.poshanai.settings.ParameterView;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operator/parameters")
@ConditionalOnCommercial
@RequiredArgsConstructor
class ParameterController {

    record ProposeParameterRequest(
            @NotNull BusinessParameter parameter,
            @Schema(nullable = true) String market,
            @Schema(nullable = true) UUID areaId,
            @NotBlank @Size(max = 50) String value,
            @NotNull LocalDate effectiveFrom) {}

    record DecideParameterRequest(@NotNull Boolean approve) {}

    private final CallerAccounts callerAccounts;
    private final ParameterAdministrationService parameterAdministrationService;

    @GetMapping
    List<ParameterView> listParameters(Authentication authentication) {
        return parameterAdministrationService.all(callerAccounts.of(authentication));
    }

    @GetMapping("/{parameter}/history")
    List<ParameterChangeView> parameterHistory(
            Authentication authentication, @PathVariable BusinessParameter parameter) {
        return parameterAdministrationService.history(callerAccounts.of(authentication), parameter);
    }

    @GetMapping("/changes")
    List<ParameterChangeView> undecidedParameterChanges(Authentication authentication) {
        return parameterAdministrationService.undecided(callerAccounts.of(authentication));
    }

    @PostMapping("/changes")
    @ResponseStatus(HttpStatus.CREATED)
    ParameterChangeView proposeParameterChange(
            Authentication authentication, @Valid @RequestBody ProposeParameterRequest request) {
        return parameterAdministrationService.propose(
                callerAccounts.of(authentication),
                request.parameter(),
                request.market(),
                request.areaId(),
                request.value(),
                request.effectiveFrom());
    }

    @PostMapping("/changes/{changeId}/decision")
    ParameterChangeView decideParameterChange(
            Authentication authentication,
            @PathVariable UUID changeId,
            @Valid @RequestBody DecideParameterRequest request) {
        return parameterAdministrationService.decide(callerAccounts.of(authentication), changeId, request.approve());
    }
}
