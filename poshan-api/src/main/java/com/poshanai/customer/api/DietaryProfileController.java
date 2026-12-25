package com.poshanai.customer.api;

import com.poshanai.catalogue.DietTag;
import com.poshanai.customer.DietaryProfile;
import com.poshanai.customer.DietaryProfileService;
import com.poshanai.customer.NutritionGoal;
import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.platform.ConditionalOnCommercial;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@ConditionalOnCommercial
@RequiredArgsConstructor
class DietaryProfileController {

    record DietaryProfileRequest(
            @Schema(nullable = true) DietTag diet,
            @NotNull @Size(max = 200) Set<UUID> excludedIngredientIds,
            @NotNull @Size(max = 30) Set<@NotBlank @Size(max = 60) String> cuisines,
            @NotNull Set<NutritionGoal> goals) {

        @Override
        public String toString() {
            return "DietaryProfileRequest[hidden]";
        }
    }

    private final CallerAccounts callerAccounts;
    private final DietaryProfileService dietaryProfileService;

    @GetMapping("/dietary-profile")
    DietaryProfile myDietaryProfile(Authentication authentication) {
        return dietaryProfileService.mine(callerAccounts.of(authentication));
    }

    @PutMapping("/dietary-profile")
    DietaryProfile saveDietaryProfile(
            Authentication authentication, @Valid @RequestBody DietaryProfileRequest request) {
        return dietaryProfileService.save(
                callerAccounts.of(authentication),
                request.diet(),
                request.excludedIngredientIds(),
                request.cuisines(),
                request.goals());
    }

    /** Somebody has an allergy after all. Which one is not asked. */
    @PostMapping("/allergy-report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reportAllergy(Authentication authentication) {
        dietaryProfileService.reportAllergy(callerAccounts.of(authentication));
    }
}
