package com.poshanai.notification;

import com.poshanai.identity.UserAccountService;
import com.poshanai.notification.internal.MessageLog;
import com.poshanai.platform.ConditionalOnCommercial;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Sends a message once per event and person. Not transactional on purpose: the mail system is called outside any
 * database transaction. If the process dies between sending and noting it, the mail goes out a second time; it is
 * never lost.
 */
@Service
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class NotificationService {

    private final UserAccountService userAccountService;
    private final MessageLog messageLog;
    private final Mailer mailer;

    /** To an address that has no account yet. It is sent again if the event is delivered again. */
    void sendToAddress(String email, String subject, String text) {
        mailer.send(new Mail(email, subject, text));
    }

    /**
     * @param text made only when the mail is really sent, because it may create a secret link
     * @return whether the message has left, now or before; false for somebody who has no active account any more
     */
    boolean send(String eventKey, String template, UUID recipient, String subject, Supplier<String> text) {
        return userAccountService
                .findActive(recipient)
                .map(account -> {
                    if (!messageLog.wasSent(eventKey, template, recipient)) {
                        mailer.send(new Mail(account.email(), subject, text.get()));
                        messageLog.markSent(eventKey, template, recipient);
                    }
                    return true;
                })
                .orElse(false);
    }
}
