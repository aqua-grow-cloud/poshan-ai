package com.poshanai.identity;

import com.poshanai.identity.internal.UserAccount;
import com.poshanai.identity.internal.UserAccountRepository;
import com.poshanai.platform.ApiProblem;
import com.poshanai.platform.Ids;
import java.time.Clock;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Maps the authenticated Keycloak identity to an application account, creating it on first sight.
 * The account is always found by the token's subject, never by anything the client sends.
 */
@Service
public class UserAccounts {

    static final String OPERATOR_ROLE = "PLATFORM_OPERATOR";

    private final UserAccountRepository accounts;
    private final Clock clock;

    UserAccounts(UserAccountRepository accounts, Clock clock) {
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional
    public AccountView resolve(Authentication authentication) {
        CurrentUser caller = CurrentUser.from(authentication);
        if (caller.subject() == null || caller.email() == null || caller.email().isBlank()) {
            throw ApiProblem.forbidden("Your account has no email address.");
        }
        boolean operator = caller.roles().contains(OPERATOR_ROLE);
        String name =
                caller.displayName() == null || caller.displayName().isBlank() ? caller.email() : caller.displayName();
        // Insert-if-absent is atomic, so two first requests at the same moment cannot create two accounts.
        accounts.insertIfAbsent(Ids.newId(), caller.subject(), caller.email(), name, operator);
        UserAccount account = accounts.findByKeycloakSubject(caller.subject()).orElseThrow();
        if (account.syncFromIdentityProvider(caller.email(), name, operator, clock.instant())) {
            accounts.save(account);
        }
        if (!account.isActive()) {
            throw ApiProblem.forbidden("Your account is disabled.");
        }
        return new AccountView(
                account.getId(), account.getKeycloakSubject(), account.getEmail(), account.getDisplayName(), operator);
    }
}
