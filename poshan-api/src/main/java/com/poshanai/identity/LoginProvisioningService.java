package com.poshanai.identity;

import com.poshanai.identity.internal.KeycloakAdminClient;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Creates and removes the login (email and password) of a person in the sign-in system. Used when someone
 * joins through a join link. The domain only sees a login id; the password goes straight to the sign-in
 * system and is never stored or logged here.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class LoginProvisioningService {

    private final KeycloakAdminClient keycloakAdminClient;

    /** Returns the new login id. Fails with a domain exception if the email is taken or the password is refused. */
    public String createLogin(NewLogin login) {
        return keycloakAdminClient.createUser(login.email(), login.firstName(), login.lastName(), login.password());
    }

    /** Undoes {@link #createLogin} when the rest of joining could not be completed. */
    public void deleteLogin(String loginId) {
        keycloakAdminClient.deleteUser(loginId);
    }
}
