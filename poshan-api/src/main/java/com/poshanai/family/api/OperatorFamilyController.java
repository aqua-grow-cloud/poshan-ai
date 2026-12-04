package com.poshanai.family.api;

import com.poshanai.family.FamilyDetailView;
import com.poshanai.family.FamilySummaryView;
import com.poshanai.family.FamilyView;
import com.poshanai.family.OperatorFamilyService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.identity.api.CurrentUserMapper;
import com.poshanai.platform.PoshanProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operator/families")
@RequiredArgsConstructor
class OperatorFamilyController {

    record CreateFamilyRequest(
            @NotBlank @Size(max = 100) String name,
            @Size(max = 500) String description) {}

    record InvitationRequest(@Size(max = 80) String label) {}

    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;
    private final OperatorFamilyService operatorFamilyService;
    private final PoshanProperties poshanProperties;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    FamilyView create(Authentication authentication, @Valid @RequestBody CreateFamilyRequest request) {
        return operatorFamilyService.createFamily(caller(authentication), request.name(), request.description());
    }

    @GetMapping
    List<FamilySummaryView> list(Authentication authentication) {
        return operatorFamilyService.listFamilies(caller(authentication));
    }

    @GetMapping("/{familyId}")
    FamilyDetailView detail(Authentication authentication, @PathVariable UUID familyId) {
        return operatorFamilyService.familyDetail(caller(authentication), familyId);
    }

    @DeleteMapping("/{familyId}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMember(Authentication authentication, @PathVariable UUID familyId, @PathVariable UUID userId) {
        operatorFamilyService.removeMember(caller(authentication), familyId, userId);
    }

    @PostMapping("/{familyId}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    InvitationLinkResponse createAdminInvitation(
            Authentication authentication, @PathVariable UUID familyId, @Valid @RequestBody InvitationRequest request) {
        return InvitationLinkResponse.of(
                operatorFamilyService.createAdminInvitation(caller(authentication), familyId, request.label()),
                poshanProperties);
    }

    @PostMapping("/{familyId}/invitations/{invitationId}/renew")
    InvitationLinkResponse renewInvitation(
            Authentication authentication, @PathVariable UUID familyId, @PathVariable UUID invitationId) {
        return InvitationLinkResponse.of(
                operatorFamilyService.renewInvitation(caller(authentication), familyId, invitationId),
                poshanProperties);
    }

    @DeleteMapping("/{familyId}/invitations/{invitationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revokeInvitation(Authentication authentication, @PathVariable UUID familyId, @PathVariable UUID invitationId) {
        operatorFamilyService.revokeInvitation(caller(authentication), familyId, invitationId);
    }

    private AccountView caller(Authentication authentication) {
        return userAccountService.find(currentUserMapper.toCurrentUser(authentication));
    }
}
