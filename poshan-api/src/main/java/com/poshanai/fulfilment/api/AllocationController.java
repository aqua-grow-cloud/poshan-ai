package com.poshanai.fulfilment.api;

import com.poshanai.fulfilment.AllocationService;
import com.poshanai.fulfilment.AllocationView;
import com.poshanai.fulfilment.CaseDetailView;
import com.poshanai.fulfilment.CaseService;
import com.poshanai.fulfilment.CaseView;
import com.poshanai.fulfilment.KitchenOption;
import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.ordering.ProblemPhoto;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operator")
@ConditionalOnCommercial
@RequiredArgsConstructor
class AllocationController {

    record MoveRequest(
            @NotNull UUID kitchenId,
            @Min(1) @Schema(nullable = true) Integer portions,
            @NotBlank @Size(max = 500) String reason) {}

    record ReassignRequest(
            @Schema(nullable = true) UUID kitchenId,
            @NotBlank @Size(max = 500) String reason) {}

    record CloseRequest(
            @NotBlank @Size(max = 60) String outcome,
            @NotBlank @Size(max = 1000) String reason) {}

    private final CallerAccounts callerAccounts;
    private final AllocationService allocationService;
    private final CaseService caseService;

    @GetMapping("/areas/{areaId}/allocation/{week}")
    AllocationView allocation(Authentication authentication, @PathVariable UUID areaId, @PathVariable LocalDate week) {
        return allocationService.overview(callerAccounts.of(authentication), areaId, week);
    }

    @PostMapping("/areas/{areaId}/allocation/{week}/confirmation")
    AllocationView confirmAllocation(
            Authentication authentication, @PathVariable UUID areaId, @PathVariable LocalDate week) {
        return allocationService.confirm(callerAccounts.of(authentication), areaId, week);
    }

    @GetMapping("/batches/{batchId}/kitchens")
    List<KitchenOption> kitchenOptions(Authentication authentication, @PathVariable UUID batchId) {
        return allocationService.options(callerAccounts.of(authentication), batchId);
    }

    @PostMapping("/batches/{batchId}/move")
    AllocationView moveWork(
            Authentication authentication, @PathVariable UUID batchId, @Valid @RequestBody MoveRequest request) {
        return allocationService.move(
                callerAccounts.of(authentication), batchId, request.kitchenId(), request.portions(), request.reason());
    }

    @GetMapping("/cases")
    List<CaseView> openCases(Authentication authentication) {
        return caseService.open(callerAccounts.of(authentication));
    }

    @GetMapping("/cases/{caseId}")
    CaseDetailView caseDetail(Authentication authentication, @PathVariable UUID caseId) {
        return caseService.detail(callerAccounts.of(authentication), caseId);
    }

    @GetMapping("/cases/{caseId}/kitchens")
    List<KitchenOption> caseKitchens(Authentication authentication, @PathVariable UUID caseId) {
        return caseService.kitchens(callerAccounts.of(authentication), caseId);
    }

    @GetMapping("/cases/{caseId}/photo")
    ResponseEntity<byte[]> casePhoto(Authentication authentication, @PathVariable UUID caseId) {
        ProblemPhoto photo = caseService.photo(callerAccounts.of(authentication), caseId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .header("Content-Disposition", "attachment")
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.content());
    }

    @PostMapping("/cases/{caseId}/take")
    CaseDetailView takeCase(Authentication authentication, @PathVariable UUID caseId) {
        return caseService.take(callerAccounts.of(authentication), caseId);
    }

    @PostMapping("/cases/{caseId}/go-on")
    CaseDetailView letKitchenGoOn(Authentication authentication, @PathVariable UUID caseId) {
        return caseService.goOn(callerAccounts.of(authentication), caseId);
    }

    @PostMapping("/cases/{caseId}/reassignment")
    CaseDetailView reassignCase(
            Authentication authentication, @PathVariable UUID caseId, @Valid @RequestBody ReassignRequest request) {
        return caseService.reassign(callerAccounts.of(authentication), caseId, request.kitchenId(), request.reason());
    }

    @PostMapping("/cases/{caseId}/substitute-approval")
    CaseDetailView approveSubstitute(Authentication authentication, @PathVariable UUID caseId) {
        return caseService.approveSubstitute(callerAccounts.of(authentication), caseId);
    }

    @PostMapping("/cases/{caseId}/give-up")
    CaseDetailView giveUpCase(Authentication authentication, @PathVariable UUID caseId) {
        return caseService.giveUp(callerAccounts.of(authentication), caseId);
    }

    @PostMapping("/cases/{caseId}/closing")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void closeCase(Authentication authentication, @PathVariable UUID caseId, @Valid @RequestBody CloseRequest request) {
        caseService.close(callerAccounts.of(authentication), caseId, request.outcome(), request.reason());
    }
}
