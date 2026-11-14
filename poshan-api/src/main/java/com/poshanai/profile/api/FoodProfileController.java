package com.poshanai.profile.api;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.identity.api.CurrentUserMapper;
import com.poshanai.profile.Diet;
import com.poshanai.profile.FoodProfileService;
import com.poshanai.profile.FoodProfileView;
import com.poshanai.profile.SaveFoodProfile;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The caller's own food preferences. No id in the path: it is always the signed-in person's. */
@RestController
@RequestMapping("/api/v1/me/profile")
@RequiredArgsConstructor
class FoodProfileController {

    record SaveRequest(
            @NotNull Diet diet,
            Integer maxCookingMinutes,
            @Size(max = 20) List<String> cuisines,
            @Size(max = 100) List<UUID> excludedIngredientIds) {}

    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;
    private final FoodProfileService foodProfileService;

    @GetMapping
    FoodProfileView profile(Authentication authentication) {
        return foodProfileService.get(caller(authentication));
    }

    @PutMapping
    FoodProfileView save(Authentication authentication, @Valid @RequestBody SaveRequest request) {
        return foodProfileService.save(
                caller(authentication),
                new SaveFoodProfile(
                        request.diet(),
                        request.maxCookingMinutes(),
                        request.cuisines(),
                        request.excludedIngredientIds()));
    }

    private AccountView caller(Authentication authentication) {
        return userAccountService.find(currentUserMapper.toCurrentUser(authentication));
    }
}
