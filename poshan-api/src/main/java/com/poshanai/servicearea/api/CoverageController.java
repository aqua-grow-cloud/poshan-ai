package com.poshanai.servicearea.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.platform.ConditionalOnCommercial;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.CoverageView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/coverage")
@ConditionalOnCommercial
@RequiredArgsConstructor
class CoverageController {

    record OpeningRequest(
            @NotBlank @Size(max = 2) String market,
            @NotBlank @Size(max = 10) String postcode) {}

    private final CallerAccounts callerAccounts;
    private final CoverageService coverageService;

    @GetMapping
    CoverageView checkCoverage(@RequestParam String market, @RequestParam String postcode) {
        return coverageService.ask(market, postcode);
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void tellMeWhenOpen(Authentication authentication, @Valid @RequestBody OpeningRequest request) {
        coverageService.tellMeWhenOpen(callerAccounts.of(authentication), request.market(), request.postcode());
    }
}
