package com.poshanai.fulfilment.api;

import com.poshanai.fulfilment.BoxLabel;
import com.poshanai.fulfilment.BoxView;
import com.poshanai.fulfilment.KitchenBatchView;
import com.poshanai.fulfilment.KitchenSetupInput;
import com.poshanai.fulfilment.KitchenSetupService;
import com.poshanai.fulfilment.KitchenSetupView;
import com.poshanai.fulfilment.KitchenWorkService;
import com.poshanai.fulfilment.NeedView;
import com.poshanai.fulfilment.PackingService;
import com.poshanai.fulfilment.ProblemInput;
import com.poshanai.fulfilment.ProblemReason;
import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.platform.ConditionalOnCommercial;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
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

/** The kitchen's day: capacity, proposals, cooking, lots, packing and problems. */
@RestController
@RequestMapping("/api/v1/kitchens/{kitchenId}")
@ConditionalOnCommercial
@RequiredArgsConstructor
class KitchenWorkController {

    record AcceptRequest(@Min(1) @Schema(nullable = true) Integer portions) {}

    record RejectRequest(@NotBlank @Size(max = 500) String reason) {}

    record LotRequest(
            @NotNull UUID ingredientId,
            @NotBlank @Size(max = 120) String supplier,
            @NotBlank @Size(max = 60) String lotNo) {}

    record MeasureRequest(
            @NotNull @DecimalMin("-50") BigDecimal coreCelsius,
            @NotNull @DecimalMin("-50") BigDecimal chilledCelsius) {}

    record ScanRequest(@NotBlank @Size(max = 20) String mealCode) {}

    record CompleteRequest(@NotNull @DecimalMin("-50") BigDecimal celsius, boolean labelled, boolean sealed) {}

    private final CallerAccounts callerAccounts;
    private final KitchenSetupService kitchenSetupService;
    private final KitchenWorkService kitchenWorkService;
    private final PackingService packingService;

    @GetMapping("/setup")
    KitchenSetupView kitchenSetup(Authentication authentication, @PathVariable UUID kitchenId) {
        return kitchenSetupService.get(callerAccounts.of(authentication), kitchenId);
    }

    @PutMapping("/setup")
    KitchenSetupView saveKitchenSetup(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @Valid @RequestBody KitchenSetupInput request) {
        return kitchenSetupService.save(callerAccounts.of(authentication), kitchenId, request);
    }

    @GetMapping("/proposals")
    List<KitchenBatchView> proposals(Authentication authentication, @PathVariable UUID kitchenId) {
        return kitchenWorkService.proposals(callerAccounts.of(authentication), kitchenId);
    }

    @PostMapping("/batches/{batchId}/acceptance")
    KitchenBatchView acceptWork(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @PathVariable UUID batchId,
            @Valid @RequestBody AcceptRequest request) {
        return kitchenWorkService.accept(callerAccounts.of(authentication), kitchenId, batchId, request.portions());
    }

    @PostMapping("/batches/{batchId}/rejection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rejectWork(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @PathVariable UUID batchId,
            @Valid @RequestBody RejectRequest request) {
        kitchenWorkService.reject(callerAccounts.of(authentication), kitchenId, batchId, request.reason());
    }

    /** Accepted work by production day. */
    @GetMapping("/schedule")
    List<KitchenBatchView> kitchenSchedule(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @RequestParam LocalDate from,
            @RequestParam LocalDate to) {
        return kitchenWorkService.schedule(callerAccounts.of(authentication), kitchenId, from, to);
    }

    @GetMapping("/shopping-list")
    List<NeedView> shoppingList(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @RequestParam LocalDate from,
            @RequestParam LocalDate to) {
        return kitchenWorkService.shoppingList(callerAccounts.of(authentication), kitchenId, from, to);
    }

    @PostMapping("/batches/{batchId}/start")
    KitchenBatchView startCooking(
            Authentication authentication, @PathVariable UUID kitchenId, @PathVariable UUID batchId) {
        return kitchenWorkService.start(callerAccounts.of(authentication), kitchenId, batchId);
    }

    @PostMapping("/batches/{batchId}/lots")
    KitchenBatchView recordLot(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @PathVariable UUID batchId,
            @Valid @RequestBody LotRequest request) {
        return kitchenWorkService.recordLot(
                callerAccounts.of(authentication),
                kitchenId,
                batchId,
                request.ingredientId(),
                request.supplier(),
                request.lotNo());
    }

    @PostMapping("/batches/{batchId}/temperatures")
    KitchenBatchView recordTemperatures(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @PathVariable UUID batchId,
            @Valid @RequestBody MeasureRequest request) {
        return kitchenWorkService.measure(
                callerAccounts.of(authentication), kitchenId, batchId, request.coreCelsius(), request.chilledCelsius());
    }

    @PostMapping("/batches/{batchId}/change-seen")
    KitchenBatchView confirmChangeSeen(
            Authentication authentication, @PathVariable UUID kitchenId, @PathVariable UUID batchId) {
        return kitchenWorkService.acknowledge(callerAccounts.of(authentication), kitchenId, batchId);
    }

    @PostMapping(path = "/batches/{batchId}/problem", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    KitchenBatchView reportKitchenProblem(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @PathVariable UUID batchId,
            @RequestParam ProblemReason reason,
            @RequestParam @Min(1) int portions,
            @RequestParam @NotBlank @Size(max = 1000) String note,
            @RequestParam(required = false) UUID replaceId,
            @RequestParam(required = false) UUID substituteId,
            @RequestPart(name = "file", required = false) MultipartFile file)
            throws IOException {
        return kitchenWorkService.reportProblem(
                callerAccounts.of(authentication),
                kitchenId,
                batchId,
                new ProblemInput(reason, portions, note, replaceId, substituteId),
                file == null ? null : file.getContentType(),
                file == null ? null : file.getBytes());
    }

    @GetMapping("/boxes")
    List<BoxView> boxes(
            Authentication authentication, @PathVariable UUID kitchenId, @RequestParam LocalDate productionDate) {
        return packingService.boxes(callerAccounts.of(authentication), kitchenId, productionDate);
    }

    @GetMapping("/boxes/{code}/label")
    BoxLabel boxLabel(Authentication authentication, @PathVariable UUID kitchenId, @PathVariable String code) {
        return packingService.label(callerAccounts.of(authentication), kitchenId, code);
    }

    @PostMapping("/boxes/{code}/meals")
    BoxView packMeal(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @PathVariable String code,
            @Valid @RequestBody ScanRequest request) {
        return packingService.scan(callerAccounts.of(authentication), kitchenId, code, request.mealCode());
    }

    @PostMapping("/boxes/{code}/completion")
    BoxView completeBox(
            Authentication authentication,
            @PathVariable UUID kitchenId,
            @PathVariable String code,
            @Valid @RequestBody CompleteRequest request) {
        return packingService.complete(
                callerAccounts.of(authentication),
                kitchenId,
                code,
                request.celsius(),
                request.labelled(),
                request.sealed());
    }

    @PostMapping("/boxes/{code}/removal-confirmed")
    BoxView confirmRemoval(Authentication authentication, @PathVariable UUID kitchenId, @PathVariable String code) {
        return packingService.confirmRemoval(callerAccounts.of(authentication), kitchenId, code);
    }
}
