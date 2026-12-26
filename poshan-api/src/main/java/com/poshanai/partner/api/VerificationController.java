package com.poshanai.partner.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.partner.DocumentFile;
import com.poshanai.partner.DocumentType;
import com.poshanai.partner.DocumentView;
import com.poshanai.partner.Vehicle;
import com.poshanai.partner.VerificationDetails;
import com.poshanai.partner.VerificationService;
import com.poshanai.partner.VerificationView;
import com.poshanai.platform.ConditionalOnCommercial;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** The partner's side of being checked. */
@RestController
@RequestMapping("/api/v1")
@ConditionalOnCommercial
@RequiredArgsConstructor
class VerificationController {

    record DetailsRequest(
            @NotBlank @Size(max = 150) String legalName,
            @NotBlank @Size(max = 40) String taxNumber,
            @Size(max = 30) @Schema(nullable = true) String salesTaxNumber,
            @Size(max = 42) @Schema(nullable = true) String iban,
            @Size(max = 30) @Schema(nullable = true) String accountNumber,
            @Size(max = 20) @Schema(nullable = true) String bankCode,
            @Size(max = 30) @Schema(nullable = true) String foodLicence,
            @Size(max = 100) @Schema(nullable = true) String publicTitle,
            @Size(max = 150) @Schema(nullable = true) String qualification,
            @Size(max = 150) @Schema(nullable = true) String issuer,
            @Schema(nullable = true) Vehicle vehicle,
            boolean insulatedTransport) {

        @Override
        public String toString() {
            return "DetailsRequest[hidden]";
        }
    }

    record SubmitRequest(@NotBlank String termsVersion) {}

    private final CallerAccounts callerAccounts;
    private final VerificationService verificationService;

    @GetMapping("/organisations/{organisationId}/verifications")
    List<VerificationView> myVerifications(Authentication authentication, @PathVariable UUID organisationId) {
        return verificationService.mine(callerAccounts.of(authentication), organisationId);
    }

    @PutMapping("/verifications/{verificationId}/details")
    VerificationView describePartner(
            Authentication authentication,
            @PathVariable UUID verificationId,
            @Valid @RequestBody DetailsRequest request) {
        return verificationService.describe(
                callerAccounts.of(authentication),
                verificationId,
                new VerificationDetails(
                        request.legalName(),
                        request.taxNumber(),
                        request.salesTaxNumber(),
                        request.iban(),
                        request.accountNumber(),
                        request.bankCode(),
                        request.foodLicence(),
                        request.publicTitle(),
                        request.qualification(),
                        request.issuer(),
                        request.vehicle(),
                        request.insulatedTransport()));
    }

    @PostMapping(path = "/verifications/{verificationId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    DocumentView addPartnerDocument(
            Authentication authentication,
            @PathVariable UUID verificationId,
            @RequestParam DocumentType type,
            @RequestParam LocalDate issuedOn,
            @RequestParam(required = false) LocalDate expiresOn,
            @RequestPart MultipartFile file)
            throws IOException {
        String name = file.getOriginalFilename() == null ? "document" : file.getOriginalFilename();
        return verificationService.addDocument(
                callerAccounts.of(authentication),
                verificationId,
                type,
                new DocumentFile(
                        name.substring(0, Math.min(name.length(), 150)), file.getContentType(), file.getBytes()),
                issuedOn,
                expiresOn);
    }

    /** Always a download, never shown inline: the file comes from outside. */
    @GetMapping("/verifications/{verificationId}/documents/{documentId}")
    ResponseEntity<byte[]> openPartnerDocument(
            Authentication authentication, @PathVariable UUID verificationId, @PathVariable UUID documentId) {
        DocumentFile file = verificationService.open(callerAccounts.of(authentication), verificationId, documentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(file.fileName(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(file.content());
    }

    @PostMapping("/verifications/{verificationId}/submit")
    VerificationView submitVerification(
            Authentication authentication,
            @PathVariable UUID verificationId,
            @Valid @RequestBody SubmitRequest request) {
        return verificationService.submit(callerAccounts.of(authentication), verificationId, request.termsVersion());
    }
}
