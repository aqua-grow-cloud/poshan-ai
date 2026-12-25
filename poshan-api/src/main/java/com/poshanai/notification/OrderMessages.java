package com.poshanai.notification;

import com.poshanai.ordering.MealProblemDecided;
import com.poshanai.ordering.MealReason;
import com.poshanai.ordering.MealsCancelled;
import com.poshanai.ordering.MealsDelivered;
import com.poshanai.ordering.PauseEnding;
import com.poshanai.ordering.SubscriptionCancelled;
import com.poshanai.ordering.SubscriptionPaused;
import com.poshanai.ordering.SubscriptionResumed;
import com.poshanai.ordering.SubscriptionStarted;
import com.poshanai.ordering.WeekPaid;
import com.poshanai.ordering.WeekPaymentFailed;
import com.poshanai.ordering.WeekPlanned;
import com.poshanai.payment.RefundPaid;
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

/** Mails to customers about their orders. They name meals and dates, never wishes, exclusions or an allergy. */
@Component
@ConditionalOnCommercial
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class OrderMessages {

    /** The customers' time. All areas are in Germany. */
    private static final DateTimeFormatter MOMENT = DateTimeFormatter.ofPattern(
                    "EEEE d MMMM yyyy, HH:mm", Locale.ENGLISH)
            .withZone(ZoneId.of("Europe/Berlin"));

    private final NotificationService notificationService;
    private final PoshanProperties poshanProperties;

    @Async
    @TransactionalEventListener
    void on(SubscriptionStarted event) {
        send(event.eventId(), "SUBSCRIPTION_STARTED", event.userId(), "Your subscription is confirmed", """
                Thank you. Your subscription to "%s" starts on %s.

                Contract number: %s
                Paid for the first week: %s

                It renews every week. You can skip, pause or cancel until the week is fixed.
                Cancel at any time, without signing in: %s/cancel
                """.formatted(
                        event.planName(),
                        event.startWeek(),
                        event.contractNo(),
                        euros(event.paidCents()),
                        poshanProperties.appBaseUrl()));
    }

    @Async
    @TransactionalEventListener
    void on(WeekPlanned event) {
        send(
                event.eventId(),
                "WEEK_PLANNED",
                event.userId(),
                "Your meals for the week of " + event.week(),
                """
                Your meals for the week of %s are planned. You can change them until %s.
                """.formatted(event.week(), MOMENT.format(event.lockAt())));
    }

    @Async
    @TransactionalEventListener
    void on(WeekPaid event) {
        send(event.eventId(), "WEEK_PAID", event.userId(), "Payment received", """
                We have received %s for the week of %s. The invoice is in your account.
                """.formatted(
                        euros(event.amountCents()), event.week()));
    }

    @Async
    @TransactionalEventListener
    void on(WeekPaymentFailed event) {
        send(
                event.eventId(),
                "WEEK_PAYMENT_FAILED",
                event.userId(),
                "Your payment did not go through",
                event.givenUp() ? """
                        We could not collect the payment for the week of %s, so this week is cancelled and nothing is
                        charged. Please give us another payment method to get meals again.
                        """.formatted(event.week()) : """
                        The payment for the week of %s was refused or needs your confirmation. We try again today.
                        Please check it now, or give us another payment method.
                        """.formatted(event.week()));
    }

    @Async
    @TransactionalEventListener
    void on(SubscriptionPaused event) {
        send(event.eventId(), "SUBSCRIPTION_PAUSED", event.userId(), "Your subscription is paused", """
                There is no delivery from %s. It goes on in the week of %s, and the next charge is on %s.
                """.formatted(
                        event.from(), event.until(), MOMENT.format(event.nextChargeAt())));
    }

    @Async
    @TransactionalEventListener
    void on(SubscriptionResumed event) {
        send(event.eventId(), "SUBSCRIPTION_RESUMED", event.userId(), "Your subscription goes on", """
                Your meals come again from the week of %s. The next charge is on %s.
                """.formatted(
                        event.week(), MOMENT.format(event.nextChargeAt())));
    }

    @Async
    @TransactionalEventListener
    void on(PauseEnding event) {
        send(event.eventId(), "PAUSE_ENDING", event.userId(), "Your pause ends soon", """
                Your meals come again from the week of %s. The next charge is on %s.
                """.formatted(
                        event.week(), MOMENT.format(event.nextChargeAt())));
    }

    @Async
    @TransactionalEventListener
    void on(SubscriptionCancelled event) {
        String cause = switch (event.cause()) {
            case CUSTOMER -> "Your cancellation arrived on " + MOMENT.format(event.receivedAt()) + ".";
            case PLAN_RETIRED -> "Your plan is no longer offered. We do not move you to another plan by ourselves.";
            case ALLERGY -> "As you asked, we have stopped all deliveries.";
        };
        send(event.eventId(), "SUBSCRIPTION_CANCELLED", event.userId(), "Your subscription is cancelled", """
                %s

                Contract number: %s
                There is no delivery and no charge from %s on. Weeks that were fixed before are still delivered,
                unless we have told you otherwise.
                """.formatted(
                        cause, event.contractNo(), event.endWeek()));
    }

    @Async
    @TransactionalEventListener
    void on(MealsCancelled event) {
        send(event.eventId(), "MEALS_CANCELLED", event.userId(), "Meals that will not come", """
                We are sorry: these meals will not be delivered.

                %s
                %s
                """.formatted(
                        String.join("\n", event.meals()),
                        event.reason() == MealReason.CUSTOMER_ABSENT
                                ? "\nWe tried to reach you and waited at your door, but nobody could take the box. Chilled food"
                                        + " cannot be delivered later, so this delivery is not refunded."
                                : "\nYou get your money back without having to ask."));
    }

    @Async
    @TransactionalEventListener
    void on(MealsDelivered event) {
        send(event.eventId(), "MEALS_DELIVERED", event.userId(), "Your meals have arrived", """
                Delivered:

                %s

                Something wrong? Tell us in your account within 24 hours.
                """.formatted(
                        String.join("\n", event.meals())));
    }

    @Async
    @TransactionalEventListener
    void on(MealProblemDecided event) {
        send(
                event.eventId(),
                "MEAL_PROBLEM_DECIDED",
                event.userId(),
                "Your report about " + event.meal(),
                """
                %s

                Refund: %s
                """.formatted(event.answer(), euros(event.refundCents())));
    }

    @Async
    @TransactionalEventListener
    void on(RefundPaid event) {
        send(event.refundId(), "REFUND_PAID", event.userId(), "Your refund", """
                We have sent %s back to your payment method. %s.
                """.formatted(
                        euros(event.amountCents()), event.reason()));
    }

    private void send(UUID eventId, String template, UUID recipient, String subject, String text) {
        notificationService.send(
                eventId.toString(),
                template,
                recipient,
                subject,
                () -> text + "\n" + poshanProperties.appBaseUrl() + "\n");
    }

    private static String euros(int cents) {
        return "%d.%02d EUR".formatted(cents / 100, cents % 100);
    }
}
