package com.poshanai.fulfilment.api;

import com.poshanai.fulfilment.CourierOption;
import com.poshanai.fulfilment.LotTrace;
import com.poshanai.fulfilment.OperatorRunView;
import com.poshanai.fulfilment.RunService;
import com.poshanai.fulfilment.TraceService;
import com.poshanai.fulfilment.TracedMeal;
import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.ordering.ProblemPhoto;
import com.poshanai.platform.ConditionalOnCommercial;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The operator's side of delivery, and tracing. */
@RestController
@RequestMapping("/api/v1/operator")
@ConditionalOnCommercial
@RequiredArgsConstructor
class RunController {

    record MoveBoxRequest(@Schema(nullable = true) UUID runId) {}

    record OfferRequest(@NotEmpty @Size(max = 50) Set<@NotNull UUID> courierIds) {}

    record AssignRequest(
            @NotNull UUID courierId,
            @Schema(nullable = true) UUID driverId,
            @NotBlank @Size(max = 500) String note) {}

    record TakeBackRequest(@NotBlank @Size(max = 500) String reason) {}

    record RecallRequest(
            @NotNull UUID ingredientId,
            @NotBlank @Size(max = 60) String lotNo,
            @NotBlank @Size(max = 1000) String reason) {}

    private final CallerAccounts callerAccounts;
    private final RunService runService;
    private final TraceService traceService;

    @GetMapping("/areas/{areaId}/runs/{week}")
    List<OperatorRunView> deliveryRuns(
            Authentication authentication, @PathVariable UUID areaId, @PathVariable LocalDate week) {
        return runService.overview(callerAccounts.of(authentication), areaId, week);
    }

    @PostMapping("/runs/{runId}/confirmation")
    OperatorRunView confirmRun(Authentication authentication, @PathVariable UUID runId) {
        return runService.confirm(callerAccounts.of(authentication), runId);
    }

    @PostMapping("/boxes/{code}/move")
    OperatorRunView moveBox(
            Authentication authentication, @PathVariable String code, @Valid @RequestBody MoveBoxRequest request) {
        return runService.moveBox(callerAccounts.of(authentication), code, request.runId());
    }

    @GetMapping("/runs/{runId}/couriers")
    List<CourierOption> courierOptions(Authentication authentication, @PathVariable UUID runId) {
        return runService.couriers(callerAccounts.of(authentication), runId);
    }

    @PostMapping("/runs/{runId}/offers")
    OperatorRunView offerRun(
            Authentication authentication, @PathVariable UUID runId, @Valid @RequestBody OfferRequest request) {
        return runService.offer(callerAccounts.of(authentication), runId, request.courierIds());
    }

    @PostMapping("/runs/{runId}/assignment")
    OperatorRunView assignRun(
            Authentication authentication, @PathVariable UUID runId, @Valid @RequestBody AssignRequest request) {
        return runService.assign(
                callerAccounts.of(authentication), runId, request.courierId(), request.driverId(), request.note());
    }

    @PostMapping("/runs/{runId}/take-back")
    OperatorRunView takeRunBack(
            Authentication authentication, @PathVariable UUID runId, @Valid @RequestBody TakeBackRequest request) {
        return runService.takeBack(callerAccounts.of(authentication), runId, request.reason());
    }

    @GetMapping("/deliveries/{deliveryId}/photo")
    ResponseEntity<byte[]> deliveryPhoto(Authentication authentication, @PathVariable UUID deliveryId) {
        ProblemPhoto photo = runService.photo(callerAccounts.of(authentication), deliveryId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .header("Content-Disposition", "attachment")
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.content());
    }

    @GetMapping("/trace/boxes/{code}")
    List<TracedMeal> traceBox(Authentication authentication, @PathVariable String code) {
        return traceService.box(callerAccounts.of(authentication), code);
    }

    @GetMapping("/trace/lots")
    LotTrace traceLot(
            Authentication authentication, @RequestParam UUID ingredientId, @RequestParam @NotBlank String lotNo) {
        return traceService.lot(callerAccounts.of(authentication), ingredientId, lotNo);
    }

    @PostMapping("/recalls")
    LotTrace recallLot(Authentication authentication, @Valid @RequestBody RecallRequest request) {
        return traceService.recall(
                callerAccounts.of(authentication), request.ingredientId(), request.lotNo(), request.reason());
    }
}
