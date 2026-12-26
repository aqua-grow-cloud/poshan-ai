package com.poshanai.ordering.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.ordering.CheckoutPreview;
import com.poshanai.ordering.CheckoutRequest;
import com.poshanai.ordering.SubscriptionService;
import com.poshanai.ordering.SubscriptionView;
import com.poshanai.platform.ConditionalOnCommercial;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/subscriptions")
@ConditionalOnCommercial
@RequiredArgsConstructor
class SubscriptionController {

    record SubscribeRequest(
            @NotNull @Valid CheckoutRequest order,
            @Min(1) int shownTotalCents,
            @NotBlank @Size(max = 200) String paymentMethod,
            @Size(max = 100) @Schema(nullable = true) String acceptedTerms) {

        @Override
        public String toString() {
            return "SubscribeRequest[hidden]";
        }
    }

    record PayRequest(
            @Size(min = 1, max = 200) @Schema(nullable = true)
            String paymentMethod) {

        @Override
        public String toString() {
            return "PayRequest[hidden]";
        }
    }

    record PauseRequest(@NotNull LocalDate from, @NotNull LocalDate until) {}

    private final CallerAccounts callerAccounts;
    private final SubscriptionService subscriptionService;

    @GetMapping
    List<SubscriptionView> mySubscriptions(Authentication authentication) {
        return subscriptionService.mine(callerAccounts.of(authentication));
    }

    /** The Mondays of the weeks that are still open for a first order. */
    @GetMapping("/start-weeks")
    List<LocalDate> startWeeks(Authentication authentication) {
        return subscriptionService.startWeeks(callerAccounts.of(authentication));
    }

    /** Price, conflicts and terms. Nothing is stored. */
    @PostMapping("/preview")
    CheckoutPreview previewSubscription(Authentication authentication, @Valid @RequestBody CheckoutRequest request) {
        return subscriptionService.preview(callerAccounts.of(authentication), request);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SubscriptionView subscribe(Authentication authentication, @Valid @RequestBody SubscribeRequest request) {
        return subscriptionService.subscribe(
                callerAccounts.of(authentication),
                request.order(),
                request.shownTotalCents(),
                request.paymentMethod(),
                request.acceptedTerms());
    }

    @PostMapping("/{subscriptionId}/payment")
    SubscriptionView pay(
            Authentication authentication, @PathVariable UUID subscriptionId, @Valid @RequestBody PayRequest request) {
        return subscriptionService.pay(callerAccounts.of(authentication), subscriptionId, request.paymentMethod());
    }

    @PutMapping("/{subscriptionId}/pause")
    SubscriptionView pauseSubscription(
            Authentication authentication,
            @PathVariable UUID subscriptionId,
            @Valid @RequestBody PauseRequest request) {
        return subscriptionService.pause(
                callerAccounts.of(authentication), subscriptionId, request.from(), request.until());
    }

    @DeleteMapping("/{subscriptionId}/pause")
    SubscriptionView resumeSubscription(Authentication authentication, @PathVariable UUID subscriptionId) {
        return subscriptionService.resume(callerAccounts.of(authentication), subscriptionId);
    }

    @PostMapping("/{subscriptionId}/cancellation")
    SubscriptionView cancelSubscription(Authentication authentication, @PathVariable UUID subscriptionId) {
        return subscriptionService.cancel(callerAccounts.of(authentication), subscriptionId);
    }
}
