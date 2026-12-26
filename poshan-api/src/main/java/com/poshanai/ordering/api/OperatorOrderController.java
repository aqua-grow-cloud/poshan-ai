package com.poshanai.ordering.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.ordering.CancellationReceipt;
import com.poshanai.ordering.CancellationService;
import com.poshanai.ordering.MealFigures;
import com.poshanai.ordering.MealFiguresService;
import com.poshanai.ordering.MealProblemService;
import com.poshanai.ordering.MealProblemView;
import com.poshanai.ordering.MealRecordView;
import com.poshanai.ordering.OpenCancellation;
import com.poshanai.ordering.OpenPaymentView;
import com.poshanai.ordering.PaymentExceptionService;
import com.poshanai.ordering.ProblemPhoto;
import com.poshanai.platform.ConditionalOnCommercial;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operator")
@ConditionalOnCommercial
@RequiredArgsConstructor
class OperatorOrderController {

    record ProblemDecisionRequest(
            @NotNull @Min(0) @Max(100) Integer refundPercent,
            @NotBlank @Size(max = 1000) String answer) {}

    record CancellationDecisionRequest(
            @Size(max = 40) @Schema(nullable = true) String contractNo) {}

    private final CallerAccounts callerAccounts;
    private final MealProblemService mealProblemService;
    private final CancellationService cancellationService;
    private final PaymentExceptionService paymentExceptionService;
    private final MealFiguresService mealFiguresService;

    @GetMapping("/areas/{areaId}/figures")
    List<MealFigures> mealFigures(
            Authentication authentication,
            @PathVariable UUID areaId,
            @RequestParam LocalDate from,
            @RequestParam LocalDate to) {
        return mealFiguresService.ofDays(callerAccounts.of(authentication), areaId, from, to);
    }

    @GetMapping("/areas/{areaId}/figures/{day}/meals")
    List<MealRecordView> mealsBehindFigures(
            Authentication authentication, @PathVariable UUID areaId, @PathVariable LocalDate day) {
        return mealFiguresService.mealsOf(callerAccounts.of(authentication), areaId, day);
    }

    @GetMapping("/meal-problems")
    List<MealProblemView> openMealProblems(Authentication authentication) {
        return mealProblemService.open(callerAccounts.of(authentication));
    }

    @GetMapping("/meal-problems/{problemId}/photo")
    ResponseEntity<byte[]> mealProblemPhoto(Authentication authentication, @PathVariable UUID problemId) {
        ProblemPhoto photo = mealProblemService.photo(callerAccounts.of(authentication), problemId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .header("Content-Disposition", "attachment")
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.content());
    }

    @PostMapping("/meal-problems/{problemId}/decision")
    MealProblemView decideMealProblem(
            Authentication authentication,
            @PathVariable UUID problemId,
            @Valid @RequestBody ProblemDecisionRequest request) {
        return mealProblemService.decide(
                callerAccounts.of(authentication), problemId, request.refundPercent(), request.answer());
    }

    @GetMapping("/cancellations")
    List<OpenCancellation> openCancellations(Authentication authentication) {
        return cancellationService.open(callerAccounts.of(authentication));
    }

    @PostMapping("/cancellations/{cancellationId}/decision")
    CancellationReceipt decideCancellation(
            Authentication authentication,
            @PathVariable UUID cancellationId,
            @Valid @RequestBody CancellationDecisionRequest request) {
        return cancellationService.decide(callerAccounts.of(authentication), cancellationId, request.contractNo());
    }

    @GetMapping("/undecided-payments")
    List<OpenPaymentView> undecidedPayments(Authentication authentication) {
        return paymentExceptionService.undecided(callerAccounts.of(authentication));
    }

    @PostMapping("/undecided-payments/{serviceWeekId}/give-up")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void giveUpPayment(Authentication authentication, @PathVariable UUID serviceWeekId) {
        paymentExceptionService.giveUp(callerAccounts.of(authentication), serviceWeekId);
    }
}
