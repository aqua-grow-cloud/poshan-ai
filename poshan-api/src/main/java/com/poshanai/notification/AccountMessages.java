package com.poshanai.notification;

import com.poshanai.identity.EmailVerificationRequested;
import com.poshanai.identity.EmailVerificationService;
import com.poshanai.identity.RegistrationRepeated;
import com.poshanai.platform.ConditionalOnCommercial;
import com.poshanai.platform.PoshanProperties;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class AccountMessages {

    private final NotificationService notificationService;
    private final EmailVerificationService emailVerificationService;
    private final PoshanProperties poshanProperties;

    @Async
    @TransactionalEventListener
    void on(EmailVerificationRequested event) {
        notificationService.send(
                event.eventId().toString(),
                "EMAIL_VERIFICATION",
                event.userId(),
                "Confirm your email address",
                () -> """
                        Please confirm your email address by opening this link within 24 hours:

                        %s/verify-email#%s

                        If you did not create an account, ignore this message.
                        """.formatted(
                                poshanProperties.appBaseUrl(), emailVerificationService.issueToken(event.userId())));
    }

    @Async
    @TransactionalEventListener
    void on(RegistrationRepeated event) {
        notificationService.send(
                event.eventId().toString(),
                "REGISTRATION_REPEATED",
                event.userId(),
                "You already have an account",
                () -> """
                        Somebody tried to create an account with this email address, but you already have one.

                        Sign in here: %s

                        If that was not you, you do not need to do anything.
                        """.formatted(poshanProperties.appBaseUrl()));
    }
}
