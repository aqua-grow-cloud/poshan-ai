package com.poshanai.servicearea.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.platform.ConditionalOnCommercial;
import com.poshanai.servicearea.AreaAdministrationService;
import com.poshanai.servicearea.AreaView;
import com.poshanai.servicearea.PostcodeDemandView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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

@RestController
@RequestMapping("/api/v1/operator/areas")
@ConditionalOnCommercial
@RequiredArgsConstructor
class OperatorAreaController {

    record CreateAreaRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 60) String timeZone,
            @NotEmpty @Size(max = 2000) Set<String> postcodes) {}

    record PostcodesRequest(@NotEmpty @Size(max = 2000) Set<String> postcodes) {}

    record AreaReadinessResponse(boolean ready, List<String> missing) {}

    private final CallerAccounts callerAccounts;
    private final AreaAdministrationService areaAdministrationService;

    @GetMapping
    List<AreaView> listAreas(Authentication authentication) {
        return areaAdministrationService.all(callerAccounts.of(authentication));
    }

    @GetMapping("/demand")
    List<PostcodeDemandView> postcodeDemand(Authentication authentication) {
        return areaAdministrationService.demand(callerAccounts.of(authentication));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AreaView createArea(Authentication authentication, @Valid @RequestBody CreateAreaRequest request) {
        return areaAdministrationService.create(
                callerAccounts.of(authentication), request.name(), request.timeZone(), request.postcodes());
    }

    @PutMapping("/{areaId}/postcodes")
    AreaView changePostcodes(
            Authentication authentication, @PathVariable UUID areaId, @Valid @RequestBody PostcodesRequest request) {
        return areaAdministrationService.changePostcodes(
                callerAccounts.of(authentication), areaId, request.postcodes());
    }

    @GetMapping("/{areaId}/readiness")
    AreaReadinessResponse areaReadiness(Authentication authentication, @PathVariable UUID areaId) {
        List<String> missing = areaAdministrationService.readiness(callerAccounts.of(authentication), areaId);
        return new AreaReadinessResponse(missing.isEmpty(), missing);
    }

    @PostMapping("/{areaId}/open")
    AreaView openArea(Authentication authentication, @PathVariable UUID areaId) {
        return areaAdministrationService.open(callerAccounts.of(authentication), areaId);
    }

    @PostMapping("/{areaId}/close")
    AreaView closeArea(Authentication authentication, @PathVariable UUID areaId) {
        return areaAdministrationService.close(callerAccounts.of(authentication), areaId);
    }
}
