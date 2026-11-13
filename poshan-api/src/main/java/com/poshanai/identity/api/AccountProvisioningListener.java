package com.poshanai.identity.api;

import com.poshanai.identity.UserAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Component;

/**
 * Creates the application account the first time a person authenticates, and refreshes it afterwards.
 * Spring Security publishes the event for a browser login (once per login) and for every bearer token
 * (once per request); a restored browser session publishes nothing, which is why requests only read
 * the account and never create it.
 */
@Component
@RequiredArgsConstructor
class AccountProvisioningListener {

    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;

    @EventListener
    void onAuthenticationSuccess(AuthenticationSuccessEvent event) {
        currentUserMapper.findCurrentUser(event.getAuthentication()).ifPresent(userAccountService::provision);
    }
}
