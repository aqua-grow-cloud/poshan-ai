package com.poshanai.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.payment.EarningKind;
import com.poshanai.payment.EarningService;
import com.poshanai.payment.NewEarning;
import com.poshanai.payment.StatementService;
import com.poshanai.support.OrderingIntegrationTest;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

/** The same service in India: rupees and Indian time from the order to the invoice. */
@TestPropertySource(properties = "poshan.commercial.markets.IN.open=true")
class IndianOrderIT extends OrderingIntegrationTest {

    @Autowired
    private EarningService earningService;

    @Autowired
    private StatementService statementService;

    @Override
    protected String market() {
        return "IN";
    }

    @Override
    protected String postcode() {
        return "500001";
    }

    @Override
    protected ZoneId zone() {
        return ZoneId.of("Asia/Kolkata");
    }

    @Test
    void anOrderIsPaidInRupeesAndLocksByIndianTime() throws Exception {
        customer("carol");
        JsonNode subscription = subscribe("carol", "card");
        assertThat(subscription.get("market").asText()).isEqualTo("IN");
        assertThat(payments.currencies()).containsExactly("INR");
        assertThat(mailer.await(email("carol"), "confirmed").text()).contains("₹100.00");
        assertThat(ok("GET", "/api/v1/me/invoices", "carol", null)
                        .at("/0/market")
                        .asText())
                .isEqualTo("IN");

        weeklyCycle.run();
        LocalDate second = first.plusWeeks(1);
        JsonNode week = week("carol", second);
        assertThat(week.get("market").asText()).isEqualTo("IN");
        // Noon in India is half past six in the morning in UTC.
        assertThat(Instant.parse(week.get("lockAt").asText())).isEqualTo(first.plusDays(3) + "T06:30:00Z");
        assertThat(mailer.await(email("carol"), "week of " + second).text()).contains("12:00");

        goTo(DayOfWeek.THURSDAY, "12:00");
        goTo(first.plusDays(3), "11:59");
        assertThat(payments.takenCents()).isEqualTo(10_000);
        goTo(first.plusDays(3), "12:00");
        assertThat(payments.takenCents()).isEqualTo(20_000);
        assertThat(mailer.await(email("carol"), "Payment received").text()).contains("₹100.00");
    }

    @Test
    void aSubscriptionDoesNotFollowItsCustomerIntoAnotherCountry() throws Exception {
        customer("carol");
        subscribe("carol", "card");
        openAnyway(areaIn("DE", "Esslingen", "70173"));

        LocalDate moved = LocalDate.parse(ok("PUT", "/api/v1/me/addresses", "carol", addressIn("DE", "70173"))
                .get("validFromWeek")
                .asText());
        goTo(DayOfWeek.THURSDAY, "12:00"); // The first week is paid already and looked at again when it locks.

        assertThat(ok("GET", "/api/v1/me/subscriptions", "carol", null)
                        .at("/0/market")
                        .asText())
                .isEqualTo("IN");
        String mealsThen = "SELECT count(*) FROM ordering.customer_meal WHERE service_date >= ?";
        assertThat(count(mealsThen, moved)).isPositive();
        assertThat(count(mealsThen + " AND reason IS DISTINCT FROM 'NO_ADDRESS'", moved))
                .isZero();
    }

    @Test
    void aMonthEndsAtMidnightInIndia() throws Exception {
        LocalDate day = LocalDate.of(2027, 1, 31);
        earningService.earn(
                new NewEarning(kitchenOrganisation, EarningKind.PORTION_COOKED, UUID.randomUUID(), day, "Dal", 4_000));
        clock.set(Instant.parse("2027-01-31T18:29:00Z"));
        statementService.closeLastMonth();
        assertThat(count("SELECT count(*) FROM payment.statement")).isZero();

        clock.set(Instant.parse("2027-01-31T18:30:00Z"));
        statementService.closeLastMonth();
        assertThat(ok("GET", "/api/v1/organisations/" + kitchenOrganisation + "/statements", "bob", null)
                        .at("/0/market")
                        .asText())
                .isEqualTo("IN");
    }
}
