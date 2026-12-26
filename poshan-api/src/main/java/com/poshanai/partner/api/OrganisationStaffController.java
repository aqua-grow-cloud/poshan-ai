package com.poshanai.partner.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.partner.ColleagueView;
import com.poshanai.partner.OrganisationInvitationView;
import com.poshanai.partner.OrganisationRole;
import com.poshanai.partner.OrganisationStaffService;
import com.poshanai.platform.ConditionalOnCommercial;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organisations")
@ConditionalOnCommercial
@RequiredArgsConstructor
class OrganisationStaffController {

    record InviteRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull OrganisationRole role,
            boolean mayAcceptWork,
            @NotNull Set<UUID> kitchenIds) {}

    record AcceptOrganisationInvitationRequest(
            @NotBlank @Size(max = 200) String token) {

        @Override
        public String toString() {
            return "AcceptOrganisationInvitationRequest[hidden]";
        }
    }

    record MemberAccessRequest(
            boolean mayAcceptWork, @NotNull Set<UUID> kitchenIds) {}

    private final CallerAccounts callerAccounts;
    private final OrganisationStaffService organisationStaffService;

    /** What everybody may do, for the owners. */
    @GetMapping("/{organisationId}/members")
    List<ColleagueView> colleagues(Authentication authentication, @PathVariable UUID organisationId) {
        return organisationStaffService.colleagues(callerAccounts.of(authentication), organisationId);
    }

    @GetMapping("/{organisationId}/invitations")
    List<OrganisationInvitationView> openOrganisationInvitations(
            Authentication authentication, @PathVariable UUID organisationId) {
        return organisationStaffService.openInvitations(callerAccounts.of(authentication), organisationId);
    }

    @PostMapping("/{organisationId}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    OrganisationInvitationView inviteColleague(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @Valid @RequestBody InviteRequest request) {
        return organisationStaffService.invite(
                callerAccounts.of(authentication),
                organisationId,
                request.email(),
                request.role(),
                request.mayAcceptWork(),
                request.kitchenIds());
    }

    @DeleteMapping("/{organisationId}/invitations/{invitationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revokeOrganisationInvitation(
            Authentication authentication, @PathVariable UUID organisationId, @PathVariable UUID invitationId) {
        organisationStaffService.revoke(callerAccounts.of(authentication), organisationId, invitationId);
    }

    @PostMapping("/invitations/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void acceptOrganisationInvitation(
            Authentication authentication, @Valid @RequestBody AcceptOrganisationInvitationRequest request) {
        organisationStaffService.accept(callerAccounts.of(authentication), request.token());
    }

    @PutMapping("/{organisationId}/members/{userId}/access")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeColleagueAccess(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @PathVariable UUID userId,
            @Valid @RequestBody MemberAccessRequest request) {
        organisationStaffService.changeAccess(
                callerAccounts.of(authentication),
                organisationId,
                userId,
                request.mayAcceptWork(),
                request.kitchenIds());
    }

    @DeleteMapping("/{organisationId}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeColleague(Authentication authentication, @PathVariable UUID organisationId, @PathVariable UUID userId) {
        organisationStaffService.remove(callerAccounts.of(authentication), organisationId, userId);
    }

    @PostMapping("/{organisationId}/hygiene-confirmation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirmHygieneInstruction(Authentication authentication, @PathVariable UUID organisationId) {
        organisationStaffService.confirmHygiene(callerAccounts.of(authentication), organisationId);
    }
}
