package com.poshanai.ordering.api;

import com.poshanai.ordering.CancellationReceipt;
import com.poshanai.ordering.CancellationService;
import com.poshanai.platform.ConditionalOnCommercial;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The public page to cancel a contract. Works without signing in. */
@RestController
@RequestMapping("/api/v1/cancellations")
@ConditionalOnCommercial
@RequiredArgsConstructor
class CancellationController {

    record CancellationRequest(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 40) String contractNo) {

        @Override
        public String toString() {
            return "CancellationRequest[hidden]";
        }
    }

    private final CancellationService cancellationService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CancellationReceipt cancelContract(@Valid @RequestBody CancellationRequest request) {
        return cancellationService.receive(request.name(), request.email(), request.contractNo());
    }

    @GetMapping("/{cancellationId}")
    CancellationReceipt cancellationReceipt(@PathVariable UUID cancellationId) {
        return cancellationService.receipt(cancellationId);
    }
}
