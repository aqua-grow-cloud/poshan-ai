package com.poshanai.notification;

import com.poshanai.partner.DocumentExpiring;
import com.poshanai.partner.OrganisationInvited;
import com.poshanai.partner.OrganisationStaffService;
import com.poshanai.partner.VerificationDecided;
import com.poshanai.platform.ConditionalOnCommercial;
import com.poshanai.platform.PoshanProperties;
import com.poshanai.servicearea.AreaOpened;
import com.poshanai.servicearea.CoverageService;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class PartnerMessages {

    private final NotificationService notificationService;
    private final OrganisationStaffService organisationStaffService;
    private final CoverageService coverageService;
    private final PoshanProperties poshanProperties;

    @Async
    @TransactionalEventListener
    void on(VerificationDecided event) {
        for (UUID owner : organisationStaffService.ownersOf(event.organisationId())) {
            notificationService.send(
                    event.eventId().toString(), "PARTNER_DECIDED", owner, "Decision about your partner account", () ->
                            """
                            The status of your partner account is now: %s

                            Reason: %s

                            Details: %s
                            If you do not agree, reply to this message and somebody else will look at it again.
                            """.formatted(event.to(), event.reason(), poshanProperties.appBaseUrl()));
        }
    }

    @Async
    @TransactionalEventListener
    void on(DocumentExpiring event) {
        for (UUID owner : organisationStaffService.ownersOf(event.organisationId())) {
            notificationService.send(
                    event.eventId().toString(), "DOCUMENT_EXPIRING", owner, "One of your documents ends soon", () ->
                            """
                            Your document %s counts until %s. Please upload a new one: %s

                            Without it you get no new work after that day.
                            """.formatted(event.type(), event.validUntil(), poshanProperties.appBaseUrl()));
        }
    }

    /** Goes to an address that may not have an account yet, so it is not in the message log. */
    @Async
    @TransactionalEventListener
    void on(OrganisationInvited event) {
        organisationStaffService
                .prepareMail(event.invitationId())
                .ifPresent(mail -> notificationService.sendToAddress(
                        mail.email(), "Invitation to work with " + mail.organisationName(), """
                        %s invites you to join their team.

                        Sign in or create an account with this email address, then open this link within 7 days:

                        %s/organisation-invitation#%s
                        """.formatted(
                                        mail.organisationName(), poshanProperties.appBaseUrl(), mail.token())));
    }

    @Async
    @TransactionalEventListener
    void on(AreaOpened event) {
        for (UUID person : coverageService.waitingFor(event.areaId())) {
            notificationService.send(
                    event.areaId().toString(),
                    "AREA_OPENED",
                    person,
                    "We now deliver to you",
                    () -> "Good news: we now deliver in " + event.areaName() + ". Choose your plan: "
                            + poshanProperties.appBaseUrl() + "\n");
        }
    }
}
