package com.poshanai.identity;

import com.poshanai.identity.internal.UserAccount;
import com.poshanai.identity.internal.UserAccountRepository;
import com.poshanai.platform.Ids;
import com.poshanai.platform.OperationNotAllowedException;
import java.time.Clock;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Maps the authenticated identity to an application account, creating it on first sight. The account is
 * always found by its login id (the identity provider's id for the person), never by anything the client sends.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class UserAccountService {

    private static final String OPERATOR_ROLE = "PLATFORM_OPERATOR";

    private final UserAccountRepository userAccountRepository;
    private final Clock clock;

    @Transactional
    public AccountView resolve(CurrentUser caller) {
        if (!caller.isIdentifiable()) {
            throw new OperationNotAllowedException("Your account has no email address.");
        }
        // Insert-if-absent is atomic, so two first requests at the same moment cannot create two accounts.
        Instant now = clock.instant();
        boolean operator = caller.hasRole(OPERATOR_ROLE);
        userAccountRepository.insertIfAbsent(
                Ids.newId(), caller.loginId(), caller.email(), caller.nameOrEmail(), operator, now);
        UserAccount account =
                userAccountRepository.findByLoginId(caller.loginId()).orElseThrow();
        account.syncFromIdentityProvider(caller.email(), caller.nameOrEmail(), operator, now);
        account.ensureActive();
        return toView(account);
    }

    private static AccountView toView(UserAccount account) {
        return new AccountView(
                account.getId(),
                account.getLoginId(),
                account.getEmail(),
                account.getDisplayName(),
                account.isPlatformOperator());
    }
}
