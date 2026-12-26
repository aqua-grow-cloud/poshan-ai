package com.poshanai.administration.api;

import com.poshanai.administration.AuditSearchService;
import com.poshanai.administration.AuditSearchView;
import com.poshanai.audit.AuditCriteria;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffMemberView;
import com.poshanai.identity.StaffPermission;
import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.platform.ConditionalOnCommercial;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@ConditionalOnCommercial
@RequiredArgsConstructor
class AdministrationController {

    record StaffPermissionRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull StaffPermission permission) {}

    private final CallerAccounts callerAccounts;
    private final StaffAccessService staffAccessService;
    private final AuditSearchService auditSearchService;

    @GetMapping("/me/permissions")
    Set<StaffPermission> myPermissions(Authentication authentication) {
        return staffAccessService.permissionsOf(
                callerAccounts.of(authentication).id());
    }

    @GetMapping("/operator/permissions")
    List<StaffMemberView> staffPermissions(Authentication authentication) {
        return staffAccessService.staff(callerAccounts.of(authentication));
    }

    @PostMapping("/operator/permissions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void grantPermission(Authentication authentication, @Valid @RequestBody StaffPermissionRequest request) {
        staffAccessService.grant(callerAccounts.of(authentication), request.email(), request.permission());
    }

    @PostMapping("/operator/permissions/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revokePermission(Authentication authentication, @Valid @RequestBody StaffPermissionRequest request) {
        staffAccessService.revoke(callerAccounts.of(authentication), request.email(), request.permission());
    }

    @GetMapping("/operator/audit")
    List<AuditSearchView> searchAuditLog(
            Authentication authentication,
            @RequestParam(required = false) UUID targetId,
            @RequestParam(required = false) UUID actorUserId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) @Size(max = 500) String purpose) {
        return auditSearchService.search(
                callerAccounts.of(authentication), new AuditCriteria(targetId, actorUserId, action, from, to), purpose);
    }
}
