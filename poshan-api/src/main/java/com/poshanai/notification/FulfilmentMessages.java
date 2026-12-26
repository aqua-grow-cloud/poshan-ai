package com.poshanai.notification;

import com.poshanai.fulfilment.CaseAlert;
import com.poshanai.fulfilment.IngredientReplaced;
import com.poshanai.fulfilment.RecallIssued;
import com.poshanai.fulfilment.RunOffered;
import com.poshanai.fulfilment.RunTakenBack;
import com.poshanai.fulfilment.WorkProposed;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.ordering.KitchenChanged;
import com.poshanai.ordering.MealsOnTheWay;
import com.poshanai.partner.OrganisationStaffService;
import com.poshanai.payment.StatementReady;
import com.poshanai.platform.ConditionalOnCommercial;
import com.poshanai.platform.PoshanProperties;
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

    private final NotificationService notificationService;
    private final OrganisationStaffService organisationStaffService;
    private final StaffAccessService staffAccessService;
    private final MarketFormat marketFormat;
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
                                        event.kitchen(),
                                        event.portions(),
                                        marketFormat.momentFor(event.organisationId(), event.respondBy()))));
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
                        """.formatted(marketFormat.moment(event.market(), event.deadline()))));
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

    @Async
    @TransactionalEventListener
    void on(RunOffered event) {
        organisationStaffService
                .ownersOf(event.organisationId())
                .forEach(owner -> send(event.eventId(), "RUN_OFFERED", owner, "A delivery run for you", """
                        %d boxes from %s, pickup on %s.

                        Please answer by %s. You may say no without any consequence.
                        """.formatted(
                                event.boxes(),
                                event.kitchen(),
                                marketFormat.momentFor(event.organisationId(), event.pickupAt()),
                                marketFormat.momentFor(event.organisationId(), event.respondBy()))));
    }

    @Async
    @TransactionalEventListener
    void on(RunTakenBack event) {
        organisationStaffService
                .ownersOf(event.organisationId())
                .forEach(owner -> send(
                        event.eventId(),
                        "RUN_TAKEN_BACK",
                        owner,
                        "Run " + event.code() + " is no longer yours",
                        """
                        Please do not come to the pickup on %s.

                        %s
                        """.formatted(
                                marketFormat.momentFor(event.organisationId(), event.pickupAt()), event.reason())));
    }

    @Async
    @TransactionalEventListener
    void on(MealsOnTheWay event) {
        send(event.eventId(), "MEALS_ON_THE_WAY", event.userId(), "Your meals are on their way", """
                %s brings your box, probably on %s.

                Your account shows a code. Please tell it at the door.
                """.formatted(
                        event.driver(), marketFormat.moment(event.market(), event.expectedAt())));
    }

    @Async
    @TransactionalEventListener
    void on(RecallIssued event) {
        send(event.eventId(), "RECALL", event.userId(), "Important: please do not eat these meals", """
                Please do not eat:

                %s

                Reason: %s

                Throw the food away. If you have eaten it and feel unwell, contact a doctor.
                """.formatted(
                        String.join("\n", event.meals()), event.reason()));
    }

    @Async
    @TransactionalEventListener
    void on(StatementReady event) {
        organisationStaffService
                .ownersOf(event.organisationId())
                .forEach(
                        owner -> send(
                                event.statementId(),
                                "STATEMENT_READY",
                                owner,
                                "Your statement for " + event.month(),
                                """
                        Your statement is ready. Please check it, and tell us in your account if a line is wrong.
                        %s
                        """.formatted(
                                                event.payable()
                                                        ? ""
                                                        : "\nWe have no approved bank details from you, so we cannot pay you yet.")));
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
