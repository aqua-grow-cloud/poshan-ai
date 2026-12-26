package com.poshanai.identity;

import com.poshanai.market.LegalDocument;
import com.poshanai.market.LegalTexts;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import java.util.Locale;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Public sign-up. The caller learns nothing about whether an email is registered: a taken one gives the same
 * answer, and its owner gets a mail. Not transactional on purpose: the sign-in system is called outside any database
 * transaction, and if the database half fails the new login is removed again.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class RegistrationService {

    private final LoginProvisioningService loginProvisioningService;
    private final RegisteredAccountService registeredAccountService;
    private final LegalTexts legalTexts;

    public void register(RegisterCommand command) {
        if (!command.adult()) {
            throw new InvalidInputException("You have to be an adult to create an account.");
        }
        legalTexts.requireCurrent(command.market(), LegalDocument.CUSTOMER_TERMS, command.termsVersion());
        String email = command.email().strip().toLowerCase(Locale.ROOT);
        String firstName = command.firstName().strip();
        String lastName = command.lastName().strip();
        String loginId;
        try {
            loginId =
                    loginProvisioningService.createLogin(new NewLogin(email, firstName, lastName, command.password()));
        } catch (BusinessRuleViolationException emailTaken) {
            registeredAccountService.tellOwner(email);
            return;
        }
        try {
            registeredAccountService.create(
                    loginId, email, firstName + " " + lastName, command.termsVersion(), command.marketing());
        } catch (RuntimeException failure) {
            undoLogin(loginId);
            throw failure;
        }
    }

    private void undoLogin(String loginId) {
        try {
            loginProvisioningService.deleteLogin(loginId);
        } catch (RuntimeException cleanupFailure) {
            log.error("Sign-up failed and login {} could not be removed; remove it by hand", loginId);
        }
    }
}
