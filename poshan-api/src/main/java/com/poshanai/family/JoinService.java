package com.poshanai.family;

import com.poshanai.identity.ConsentTexts;
import com.poshanai.identity.LoginProvisioningService;
import com.poshanai.identity.NewLogin;
import com.poshanai.platform.InvalidInputException;
import java.util.Locale;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Joining a family with a join link: the person fills in a form and we create their login, account and
 * membership. Not itself transactional on purpose: the sign-in system is called outside any database
 * transaction, and if the database half fails the new login is removed again.
 *
 * <ol>
 *   <li>check the link can be used and the declaration text is current (nothing created yet)
 *   <li>create the login in the sign-in system (refuses a taken email or a weak password)
 *   <li>one transaction: account, consent, membership, link used, audit
 *   <li>if that fails: delete the login again
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class JoinService {

    private final JoinLinkService joinLinkService;
    private final LoginProvisioningService loginProvisioningService;
    private final InvitationAcceptanceService invitationAcceptanceService;

    public void join(JoinCommand command) {
        joinLinkService.requireOpen(command.token());
        if (!ConsentTexts.isCurrentNoAllergyDeclaration(command.declarationVersion())) {
            throw new InvalidInputException("The declaration text has changed. Reload the page and read it again.");
        }
        String email = command.email().strip().toLowerCase(Locale.ROOT);
        String firstName = command.firstName().strip();
        String lastName = command.lastName().strip();

        String loginId =
                loginProvisioningService.createLogin(new NewLogin(email, firstName, lastName, command.password()));
        try {
            invitationAcceptanceService.accept(
                    command.token(), loginId, email, firstName + " " + lastName, command.declarationVersion());
        } catch (RuntimeException failure) {
            undoLogin(loginId);
            throw failure;
        }
    }

    private void undoLogin(String loginId) {
        try {
            loginProvisioningService.deleteLogin(loginId);
        } catch (RuntimeException cleanupFailure) {
            log.error("Joining failed and login {} could not be removed; remove it by hand", loginId);
        }
    }
}
