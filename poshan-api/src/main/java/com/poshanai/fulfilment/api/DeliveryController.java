package com.poshanai.fulfilment.api;

import com.poshanai.fulfilment.DeliveryFailure;
import com.poshanai.fulfilment.DeliveryService;
import com.poshanai.fulfilment.FailureInput;
import com.poshanai.fulfilment.HandoverService;
import com.poshanai.fulfilment.OfferView;
import com.poshanai.fulfilment.ProofInput;
import com.poshanai.fulfilment.RunView;
import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.platform.ConditionalOnCommercial;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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

/** The delivery partner's side: offers, runs and every stop. */
@RestController
@RequestMapping("/api/v1/organisations/{organisationId}")
@ConditionalOnCommercial
@RequiredArgsConstructor
class DeliveryController {

    record AcceptOfferRequest(@Schema(nullable = true) UUID driverId) {}

    record RejectOfferRequest(
            @Size(max = 500) @Schema(nullable = true) String reason) {}

    record DriverRequest(@NotNull UUID driverId) {}

    record ReasonRequest(@NotBlank @Size(max = 500) String reason) {}

    record BoxRequest(@NotBlank @Size(max = 20) String boxCode) {}

    record ReceiptRequest(@Min(1) int boxes, boolean goodCondition) {}

    record OrderRequest(@NotEmpty @Size(max = 200) List<@NotNull UUID> stopIds) {}

    private final CallerAccounts callerAccounts;
    private final DeliveryService deliveryService;
    private final HandoverService handoverService;

    @GetMapping("/delivery-offers")
    List<OfferView> deliveryOffers(Authentication authentication, @PathVariable UUID organisationId) {
        return deliveryService.offers(callerAccounts.of(authentication), organisationId);
    }

    @PostMapping("/delivery-offers/{offerId}/acceptance")
    RunView acceptRun(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID offerId,
            @Valid @RequestBody AcceptOfferRequest request) {
        return deliveryService.accept(callerAccounts.of(authentication), organisationId, offerId, request.driverId());
    }

    @PostMapping("/delivery-offers/{offerId}/rejection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rejectRun(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID offerId,
            @Valid @RequestBody RejectOfferRequest request) {
        deliveryService.reject(callerAccounts.of(authentication), organisationId, offerId, request.reason());
    }

    @GetMapping("/runs")
    List<RunView> runs(Authentication authentication, @PathVariable UUID organisationId) {
        return deliveryService.runs(callerAccounts.of(authentication), organisationId);
    }

    @PutMapping("/runs/{runId}/driver")
    RunView changeDriver(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID runId,
            @Valid @RequestBody DriverRequest request) {
        return deliveryService.changeDriver(
                callerAccounts.of(authentication), organisationId, runId, request.driverId());
    }

    @PostMapping("/runs/{runId}/withdrawal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void giveRunBack(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID runId,
            @Valid @RequestBody ReasonRequest request) {
        deliveryService.withdraw(callerAccounts.of(authentication), organisationId, runId, request.reason());
    }

    @PostMapping("/runs/{runId}/boxes")
    RunView collectBox(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID runId,
            @Valid @RequestBody BoxRequest request) {
        return handoverService.take(callerAccounts.of(authentication), organisationId, runId, request.boxCode());
    }

    @PostMapping("/runs/{runId}/receipt")
    RunView confirmReceipt(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID runId,
            @Valid @RequestBody ReceiptRequest request) {
        return handoverService.confirmByDriver(
                callerAccounts.of(authentication), organisationId, runId, request.boxes(), request.goodCondition());
    }

    @PostMapping("/runs/{runId}/start")
    RunView startRun(Authentication authentication, @PathVariable UUID organisationId, @PathVariable UUID runId) {
        return deliveryService.start(callerAccounts.of(authentication), organisationId, runId);
    }

    @PutMapping("/runs/{runId}/order")
    RunView reorderStops(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID runId,
            @Valid @RequestBody OrderRequest request) {
        return deliveryService.reorder(callerAccounts.of(authentication), organisationId, runId, request.stopIds());
    }

    @PostMapping("/runs/{runId}/breakdown")
    RunView reportBreakdown(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID runId,
            @Valid @RequestBody ReasonRequest request) {
        return deliveryService.breakDown(callerAccounts.of(authentication), organisationId, runId, request.reason());
    }

    /** The driver has called or messaged the customer. */
    @PostMapping("/runs/{runId}/stops/{stopId}/contact")
    RunView recordContact(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID runId,
            @PathVariable UUID stopId) {
        return deliveryService.contacted(callerAccounts.of(authentication), organisationId, runId, stopId);
    }

    @PostMapping(path = "/runs/{runId}/stops/{stopId}/delivery", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    RunView recordDelivery(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID runId,
            @PathVariable UUID stopId,
            @RequestParam @NotBlank @Size(max = 20) String boxCode,
            @RequestParam(required = false) @Size(max = 10) String handoverCode,
            @RequestParam(required = false) Instant at,
            @RequestPart(name = "file", required = false) MultipartFile file)
            throws IOException {
        return deliveryService.deliver(
                callerAccounts.of(authentication),
                organisationId,
                runId,
                stopId,
                new ProofInput(
                        boxCode,
                        handoverCode,
                        file == null ? null : file.getContentType(),
                        file == null ? null : file.getBytes(),
                        at));
    }

    @PostMapping(path = "/runs/{runId}/stops/{stopId}/failure", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    RunView recordFailedDelivery(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID runId,
            @PathVariable UUID stopId,
            @RequestParam DeliveryFailure reason,
            @RequestParam @NotBlank @Size(max = 1000) String note,
            @RequestParam(required = false) Instant at,
            @RequestPart(name = "file", required = false) MultipartFile file)
            throws IOException {
        return deliveryService.fail(
                callerAccounts.of(authentication),
                organisationId,
                runId,
                stopId,
                new FailureInput(
                        reason,
                        note,
                        file == null ? null : file.getContentType(),
                        file == null ? null : file.getBytes(),
                        at));
    }
}
