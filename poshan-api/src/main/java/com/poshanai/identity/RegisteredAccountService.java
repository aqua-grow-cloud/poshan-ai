package com.poshanai.identity;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.platform.Ids;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The database half of signing up: account, consents, audit and the event that sends the link, or none of them. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class RegisteredAccountService {

    private final UserAccountService userAccountService;
    private final ConsentService consentService;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;

    @Transactional
    void create(String loginId, String email, String displayName, boolean marketing) {
        CurrentUser newUser = new CurrentUser(loginId, email, displayName, List.of());
        userAccountService.provision(newUser);
        AccountView account = userAccountService.find(newUser);
        consentService.grant(account.id(), ConsentType.ADULT_DECLARATION, ConsentTexts.CUSTOMER_TERMS_VERSION);
        consentService.grant(account.id(), ConsentType.CUSTOMER_TERMS, ConsentTexts.CUSTOMER_TERMS_VERSION);
        if (marketing) {
            consentService.grant(account.id(), ConsentType.MARKETING, ConsentTexts.CUSTOMER_TERMS_VERSION);
        }
        auditService.record(AuditAction.ACCOUNT_REGISTERED, account.id(), null, "user_account", account.id(), Map.of());
        applicationEventPublisher.publishEvent(new EmailVerificationRequested(Ids.newId(), account.id()));
    }

    @Transactional
    void tellOwner(String email) {
        userAccountService
                .findActiveByEmail(email)
                .ifPresent(owner ->
                        applicationEventPublisher.publishEvent(new RegistrationRepeated(Ids.newId(), owner.id())));
    }
}
