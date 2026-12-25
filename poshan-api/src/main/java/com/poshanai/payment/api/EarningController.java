package com.poshanai.payment.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.payment.EarningService;
import com.poshanai.payment.EarningView;
import com.poshanai.payment.StatementService;
import com.poshanai.payment.StatementView;
import com.poshanai.platform.ConditionalOnCommercial;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@ConditionalOnCommercial
@RequiredArgsConstructor
class EarningController {

    record DisputeRequest(@NotBlank @Size(max = 1000) String note) {}

    record DecisionRequest(
            @Min(-10_000_000) @Max(10_000_000) int amountCents,
            @NotBlank @Size(max = 1000) String answer) {}

    record DeductionRequest(
            @Min(1) @Max(10_000_000) int amountCents,
            @NotNull LocalDate day,
            @NotBlank @Size(max = 500) String reason) {}

    record PaymentRequest(
            @NotNull LocalDate paidOn,
            @NotBlank @Size(max = 140) String bankReference) {}

    private final CallerAccounts callerAccounts;
    private final EarningService earningService;
    private final StatementService statementService;

    /** @param month for example 2027-01 */
    @GetMapping("/organisations/{organisationId}/earnings")
    List<EarningView> myEarnings(
            Authentication authentication, @PathVariable UUID organisationId, @RequestParam YearMonth month) {
        return earningService.mine(callerAccounts.of(authentication), organisationId, month);
    }

    @PostMapping("/organisations/{organisationId}/earnings/{earningId}/dispute")
    EarningView disputeEarning(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID earningId,
            @Valid @RequestBody DisputeRequest request) {
        return earningService.dispute(callerAccounts.of(authentication), organisationId, earningId, request.note());
    }

    @GetMapping("/organisations/{organisationId}/statements")
    List<StatementView> myStatements(Authentication authentication, @PathVariable UUID organisationId) {
        return statementService.mine(callerAccounts.of(authentication), organisationId);
    }

    @GetMapping("/operator/organisations/{organisationId}/earnings")
    List<EarningView> partnerEarnings(
            Authentication authentication, @PathVariable UUID organisationId, @RequestParam YearMonth month) {
        return earningService.forFinance(callerAccounts.of(authentication), organisationId, month);
    }

    @PostMapping("/operator/organisations/{organisationId}/deductions")
    EarningView deductFromPartner(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @Valid @RequestBody DeductionRequest request) {
        return earningService.deduct(
                callerAccounts.of(authentication),
                organisationId,
                request.amountCents(),
                request.day(),
                request.reason());
    }

    @GetMapping("/operator/disputed-earnings")
    List<EarningView> disputedEarnings(Authentication authentication) {
        return earningService.disputed(callerAccounts.of(authentication));
    }

    @PostMapping("/operator/disputed-earnings/{earningId}/decision")
    EarningView decideDispute(
            Authentication authentication, @PathVariable UUID earningId, @Valid @RequestBody DecisionRequest request) {
        return earningService.decide(
                callerAccounts.of(authentication), earningId, request.amountCents(), request.answer());
    }

    @GetMapping("/operator/statements")
    List<StatementView> unpaidStatements(Authentication authentication) {
        return statementService.unpaid(callerAccounts.of(authentication));
    }

    @PostMapping("/operator/statements/{statementId}/approval")
    StatementView approveStatement(Authentication authentication, @PathVariable UUID statementId) {
        return statementService.approve(callerAccounts.of(authentication), statementId);
    }

    @PostMapping("/operator/statements/{statementId}/payment")
    StatementView recordStatementPayment(
            Authentication authentication, @PathVariable UUID statementId, @Valid @RequestBody PaymentRequest request) {
        return statementService.recordPayment(
                callerAccounts.of(authentication), statementId, request.paidOn(), request.bankReference());
    }
}
