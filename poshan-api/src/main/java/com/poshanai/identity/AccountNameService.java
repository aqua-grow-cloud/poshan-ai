package com.poshanai.identity;

import com.poshanai.identity.internal.KeycloakAdminClient;
import com.poshanai.platform.InvalidInputException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Changes the name of the caller's own account. The sign-in system owns the name, so it is changed there
 * first and then copied to the application account; the call to it is never made inside a database
 * transaction. Only the caller's own account is ever touched: it comes from the validated identity.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AccountNameService {

    private final KeycloakAdminClient keycloakAdminClient;
    private final UserAccountService userAccountService;

    public AccountView rename(AccountView caller, String firstName, String lastName) {
        String first = firstName == null ? "" : firstName.strip();
        String last = lastName == null ? "" : lastName.strip();
        if (first.isEmpty() || last.isEmpty()) {
            throw new InvalidInputException("Enter a first and a last name.");
        }
        keycloakAdminClient.updateName(caller.loginId(), first, last);
        return userAccountService.changeDisplayName(caller.id(), first + " " + last);
    }
}
