package com.poshanai.partner.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.partner.CheckResult;
import com.poshanai.partner.DocumentView;
import com.poshanai.partner.VerificationService;
import com.poshanai.partner.VerificationStatus;
import com.poshanai.partner.VerificationView;
import com.poshanai.platform.ConditionalOnCommercial;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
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
@RequestMapping("/api/v1/operator/verifications")
@ConditionalOnCommercial
@RequiredArgsConstructor
class OperatorVerificationController {

    record CheckDocumentRequest(
            @NotNull CheckResult result,
            @Schema(nullable = true) LocalDate validUntil) {}

    record DecisionRequest(
            @NotNull VerificationStatus decision,
            @NotBlank @Size(max = 1000) String reason) {}

    private final CallerAccounts callerAccounts;
    private final VerificationService verificationService;

    @GetMapping
    List<VerificationView> verificationsWithStatus(
            Authentication authentication, @RequestParam VerificationStatus status) {
        return verificationService.withStatus(callerAccounts.of(authentication), status);
    }

    @PostMapping("/{verificationId}/documents/{documentId}/check")
    DocumentView checkPartnerDocument(
            Authentication authentication,
            @PathVariable UUID verificationId,
            @PathVariable UUID documentId,
            @Valid @RequestBody CheckDocumentRequest request) {
        return verificationService.checkDocument(
                callerAccounts.of(authentication), verificationId, documentId, request.result(), request.validUntil());
    }

    @PostMapping("/{verificationId}/decision")
    VerificationView decideOnPartner(
            Authentication authentication,
            @PathVariable UUID verificationId,
            @Valid @RequestBody DecisionRequest request) {
        return verificationService.decide(
                callerAccounts.of(authentication), verificationId, request.decision(), request.reason());
    }
}
