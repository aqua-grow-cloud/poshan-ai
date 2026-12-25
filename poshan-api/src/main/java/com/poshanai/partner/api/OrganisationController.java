package com.poshanai.partner.api;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.identity.api.CurrentUserMapper;
import com.poshanai.partner.MyOrganisationView;
import com.poshanai.partner.OrganisationDetailView;
import com.poshanai.partner.PartnerOrganisationService;
import com.poshanai.platform.ConditionalOnCommercial;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organisations")
@ConditionalOnCommercial
@RequiredArgsConstructor
class OrganisationController {

    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;
    private final PartnerOrganisationService partnerOrganisationService;

    @GetMapping
    List<MyOrganisationView> myOrganisations(Authentication authentication) {
        return partnerOrganisationService.myOrganisations(caller(authentication));
    }

    @GetMapping("/{organisationId}")
    OrganisationDetailView myOrganisation(Authentication authentication, @PathVariable UUID organisationId) {
        return partnerOrganisationService.detail(caller(authentication), organisationId);
    }

    private AccountView caller(Authentication authentication) {
        return userAccountService.find(currentUserMapper.toCurrentUser(authentication));
    }
}
