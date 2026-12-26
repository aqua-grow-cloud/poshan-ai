package com.poshanai.partner.api;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.identity.api.CurrentUserMapper;
import com.poshanai.partner.OperatorOrganisationService;
import com.poshanai.partner.OrganisationDetailView;
import com.poshanai.partner.OrganisationRole;
import com.poshanai.partner.OrganisationType;
import com.poshanai.partner.OrganisationView;
import com.poshanai.platform.ConditionalOnCommercial;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
@RequestMapping("/api/v1/operator/organisations")
@ConditionalOnCommercial
@RequiredArgsConstructor
class OperatorOrganisationController {

    record CreateOrganisationRequest(
            @NotBlank @Size(max = 2) String market,
            @NotNull OrganisationType type,
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 254) String ownerEmail) {}

    record AddOrganisationMemberRequest(
            @NotBlank @Size(max = 254) String email,
            @NotNull OrganisationRole role) {}

    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;
    private final OperatorOrganisationService operatorOrganisationService;

    @GetMapping
    List<OrganisationView> listOrganisations(Authentication authentication) {
        return operatorOrganisationService.list(caller(authentication));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    OrganisationView createOrganisation(
            Authentication authentication, @Valid @RequestBody CreateOrganisationRequest request) {
        return operatorOrganisationService.create(
                caller(authentication), request.market(), request.type(), request.name(), request.ownerEmail());
    }

    @GetMapping("/{organisationId}")
    OrganisationDetailView organisationDetail(Authentication authentication, @PathVariable UUID organisationId) {
        return operatorOrganisationService.detail(caller(authentication), organisationId);
    }

    @PostMapping("/{organisationId}/members")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void addOrganisationMember(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @Valid @RequestBody AddOrganisationMemberRequest request) {
        operatorOrganisationService.addMember(caller(authentication), organisationId, request.email(), request.role());
    }

    @DeleteMapping("/{organisationId}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeOrganisationMember(
            Authentication authentication, @PathVariable UUID organisationId, @PathVariable UUID userId) {
        operatorOrganisationService.removeMember(caller(authentication), organisationId, userId);
    }

    private AccountView caller(Authentication authentication) {
        return userAccountService.find(currentUserMapper.toCurrentUser(authentication));
    }
}
