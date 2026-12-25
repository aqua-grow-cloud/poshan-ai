package com.poshanai.notification;

import com.poshanai.fulfilment.CaseAlert;
import com.poshanai.fulfilment.IngredientReplaced;
import com.poshanai.fulfilment.WorkProposed;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.ordering.KitchenChanged;
import com.poshanai.partner.OrganisationStaffService;
import com.poshanai.platform.ConditionalOnCommercial;
import com.poshanai.platform.PoshanProperties;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Mails to kitchens, operators and customers about the work on ordered meals. */
@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class FulfilmentMessages {

    private static final DateTimeFormatter MOMENT = DateTimeFormatter.ofPattern(
                    "EEEE d MMMM yyyy, HH:mm", Locale.ENGLISH)
            .withZone(ZoneId.of("Europe/Berlin"));

    private final NotificationService notificationService;
    private final OrganisationStaffService organisationStaffService;
    private final StaffAccessService staffAccessService;
    private final PoshanProperties poshanProperties;

    @Async
    @TransactionalEventListener
    void on(WorkProposed event) {
        organisationStaffService
                .ownersOf(event.organisationId())
                .forEach(owner ->
                        send(event.eventId(), "WORK_PROPOSED", owner, "New work for " + event.kitchen(), """
                        We would like %s to cook %d portions.

                        Please answer by %s. No answer counts as a no.
                        """.formatted(
                                        event.kitchen(), event.portions(), MOMENT.format(event.respondBy()))));
    }

    @Async
    @TransactionalEventListener
    void on(CaseAlert event) {
        staffAccessService
                .holdersOf(StaffPermission.OPERATIONS)
                .forEach(operator -> send(
                        event.eventId(),
                        "CASE_ALERT",
                        operator,
                        (event.unattended() ? "Nobody has taken it: " : "Critical: ") + event.kind(),
                        """
                        Confirmed meals are at risk. Time to act: until %s.

                        Open the queue of cases to see the cause and what you can do.
                        """.formatted(MOMENT.format(event.deadline()))));
    }

    @Async
    @TransactionalEventListener
    void on(KitchenChanged event) {
        send(event.eventId(), "KITCHEN_CHANGED", event.userId(), "Another kitchen cooks for you", """
                Your meals come as planned, but from another kitchen:

                %s
                """.formatted(
                        String.join("\n", event.meals())));
    }

    @Async
    @TransactionalEventListener
    void on(IngredientReplaced event) {
        send(event.eventId(), "INGREDIENT_REPLACED", event.userId(), "A change in " + event.meal(), """
                In %s for %s, %s is replaced by %s. The label on the box shows it.
                """.formatted(
                        event.meal(), event.serviceDate(), event.replaced(), event.substitute()));
    }

    private void send(UUID eventId, String template, UUID recipient, String subject, String text) {
        notificationService.send(
                eventId.toString(),
                template,
                recipient,
                subject,
                () -> text + "\n" + poshanProperties.appBaseUrl() + "\n");
    }
}
