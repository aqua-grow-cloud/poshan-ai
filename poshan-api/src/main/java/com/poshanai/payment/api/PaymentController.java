package com.poshanai.payment.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.payment.InvoiceService;
import com.poshanai.payment.InvoiceView;
import com.poshanai.payment.RefundService;
import com.poshanai.payment.RefundView;
import com.poshanai.platform.ConditionalOnCommercial;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
@RequestMapping("/api/v1")
@ConditionalOnCommercial
@RequiredArgsConstructor
class PaymentController {

    record RefundDecisionRequest(@NotNull Boolean approve) {}

    private final CallerAccounts callerAccounts;
    private final InvoiceService invoiceService;
    private final RefundService refundService;

    @GetMapping("/me/invoices")
    List<InvoiceView> myInvoices(Authentication authentication) {
        return invoiceService.mine(callerAccounts.of(authentication));
    }

    @GetMapping("/operator/refunds")
    List<RefundView> refundsAwaitingApproval(Authentication authentication) {
        return refundService.awaitingApproval(callerAccounts.of(authentication));
    }

    @PostMapping("/operator/refunds/{refundId}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decideRefund(
            Authentication authentication,
            @PathVariable UUID refundId,
            @Valid @RequestBody RefundDecisionRequest request) {
        refundService.decide(callerAccounts.of(authentication), refundId, request.approve());
    }
}
