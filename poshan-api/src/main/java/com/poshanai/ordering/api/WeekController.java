package com.poshanai.ordering.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.offering.MealOffer;
import com.poshanai.ordering.MealProblemService;
import com.poshanai.ordering.MealProblemView;
import com.poshanai.ordering.ProblemPhoto;
import com.poshanai.ordering.WeekService;
import com.poshanai.ordering.WeekView;
import com.poshanai.platform.ConditionalOnCommercial;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/me")
@ConditionalOnCommercial
@RequiredArgsConstructor
class WeekController {

    record SwapRequest(@NotNull UUID mealId) {}

    private final CallerAccounts callerAccounts;
    private final WeekService weekService;
    private final MealProblemService mealProblemService;

    @GetMapping("/weeks/{monday}")
    List<WeekView> myWeek(Authentication authentication, @PathVariable LocalDate monday) {
        return weekService.week(callerAccounts.of(authentication), monday);
    }

    @PostMapping("/meals/{customerMealId}/skip")
    WeekView skipMeal(Authentication authentication, @PathVariable UUID customerMealId) {
        return weekService.skip(callerAccounts.of(authentication), customerMealId);
    }

    @DeleteMapping("/meals/{customerMealId}/skip")
    WeekView undoSkip(Authentication authentication, @PathVariable UUID customerMealId) {
        return weekService.undoSkip(callerAccounts.of(authentication), customerMealId);
    }

    /** Skips every meal of the same day. */
    @PostMapping("/meals/{customerMealId}/skip-day")
    WeekView skipDay(Authentication authentication, @PathVariable UUID customerMealId) {
        return weekService.skipDay(callerAccounts.of(authentication), customerMealId);
    }

    @GetMapping("/meals/{customerMealId}/swaps")
    List<MealOffer> swapOptions(Authentication authentication, @PathVariable UUID customerMealId) {
        return weekService.swaps(callerAccounts.of(authentication), customerMealId);
    }

    @PostMapping("/meals/{customerMealId}/swap")
    WeekView swapMeal(
            Authentication authentication, @PathVariable UUID customerMealId, @Valid @RequestBody SwapRequest request) {
        return weekService.swap(callerAccounts.of(authentication), customerMealId, request.mealId());
    }

    @GetMapping("/meal-problems")
    List<MealProblemView> myMealProblems(Authentication authentication) {
        return mealProblemService.mine(callerAccounts.of(authentication));
    }

    @PostMapping(path = "/meals/{customerMealId}/problem", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    MealProblemView reportMealProblem(
            Authentication authentication,
            @PathVariable UUID customerMealId,
            @RequestParam @NotBlank @Size(max = 2000) String description,
            @RequestPart(name = "file", required = false) MultipartFile file)
            throws IOException {
        return mealProblemService.report(
                callerAccounts.of(authentication),
                customerMealId,
                description,
                file == null ? null : new ProblemPhoto(file.getContentType(), file.getBytes()));
    }
}
