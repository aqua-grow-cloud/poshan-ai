package com.poshanai.notification;

import com.poshanai.offering.ContentReviewed;
import com.poshanai.offering.LicenceEnding;
import com.poshanai.partner.OrganisationStaffService;
import com.poshanai.platform.ConditionalOnCommercial;
import com.poshanai.platform.PoshanProperties;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class ContentMessages {

    private final NotificationService notificationService;
    private final OrganisationStaffService organisationStaffService;
    private final PoshanProperties poshanProperties;

    @Async
    @TransactionalEventListener
    void on(ContentReviewed event) {
        for (UUID owner : organisationStaffService.ownersOf(event.organisationId())) {
            notificationService.send(
                    event.eventId().toString(),
                    "CONTENT_REVIEWED",
                    owner,
                    event.approved() ? "Your content was approved" : "Your content needs changes",
                    () -> """
                            "%s" was %s.

                            %s

                            %s
                            """.formatted(
                            event.title(),
                            event.approved() ? "approved. You decide when to publish it" : "reviewed and needs changes",
                            event.reason() == null ? "" : event.reason(),
                            poshanProperties.appBaseUrl()));
        }
    }

    @Async
    @TransactionalEventListener
    void on(LicenceEnding event) {
        for (UUID owner : organisationStaffService.ownersOf(event.organisationId())) {
            notificationService.send(event.eventId().toString(), "LICENCE_ENDING", owner, "A licence ends soon", () ->
                    """
                            The licence for "%s" ends on %s. After that day the recipe is not used for new weeks.
                            """.formatted(event.recipeName(), event.until()));
        }
    }
}
