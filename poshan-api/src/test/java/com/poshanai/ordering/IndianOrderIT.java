package com.poshanai.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.identity.ConsentService;
import com.poshanai.identity.ConsentType;
import com.poshanai.market.LegalDocument;
import com.poshanai.payment.EarningKind;
import com.poshanai.payment.EarningService;
import com.poshanai.payment.NewEarning;
import com.poshanai.payment.StatementService;
import com.poshanai.support.OrderingIntegrationTest;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

/** The same service in India: rupees and Indian time from the order to the invoice. */
@TestPropertySource(
        properties = {
            "poshan.commercial.markets.IN.open=true",
            "poshan.commercial.markets.IN.seller=Poshan Foods, Road 1, Hyderabad, Telangana 500001",
            "poshan.commercial.markets.IN.seller-tax-number=36AAPFU0939F1ZV",
            "poshan.commercial.markets.IN.complaints-contact=A. Rao, Grievance Officer, care@poshan.test"
        })
class IndianOrderIT extends OrderingIntegrationTest {

    @Autowired
    private EarningService earningService;

    @Autowired
    private StatementService statementService;

    @Autowired
    private FailedEventPublications failedEventPublications;

    @Autowired
    private ConsentService consentService;

    private UUID subscription;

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
    void anInvoiceHasEverythingAnIndianTaxInvoiceNeeds() throws Exception {
        customer("carol");
        subscribe("carol", "card");
        JsonNode invoice = ok("GET", "/api/v1/me/invoices", "carol", null).get(0);
        assertThat(invoice.get("number").asText())
                .matches("IN-\\d\\d-\\d\\d-\\d{7}")
                .hasSizeLessThanOrEqualTo(16);
        assertThat(invoice.get("seller").asText())
                .isEqualTo("Poshan Foods, Road 1, Hyderabad, Telangana 500001, GSTIN 36AAPFU0939F1ZV");
        assertThat(invoice.get("place").asText()).isEqualTo("Telangana (36)");
        assertThat(invoice.get("serviceCode").asText()).isEqualTo("SAC 996331");
        assertThat(invoice.get("note").asText()).contains("reverse charge");
        // 5 % contained in 100 rupees, in two equal halves.
        JsonNode tax = invoice.at("/taxes/0");
        assertThat(tax.get("taxCents").asInt()).isEqualTo(476);
        assertThat(tax.get("shares").toString())
                .isEqualTo("[{\"name\":\"CGST\",\"percent\":2.5,\"cents\":238},"
                        + "{\"name\":\"SGST\",\"percent\":2.5,\"cents\":238}]");
    }

    @Test
    void theFirstOrderInACountryNeedsItsOwnTerms() throws Exception {
        customer("carol");
        String german = terms("DE", LegalDocument.CUSTOMER_TERMS);
        String indian = terms("IN", LegalDocument.CUSTOMER_TERMS);
        consentService.grant(userId("carol"), ConsentType.CUSTOMER_TERMS, german);
        assertThat(ok("POST", SUBSCRIPTIONS + "/preview", "carol", order())
                        .get("termsToAccept")
                        .asText())
                .isEqualTo(indian);

        Map<String, Object> request =
                new HashMap<>(Map.of("order", order(), "shownTotalCents", 10_000, "paymentMethod", "card"));
        assertThat(call("POST", SUBSCRIPTIONS, "carol", request).statusCode()).isEqualTo(409);
        request.put("acceptedTerms", german);
        assertThat(call("POST", SUBSCRIPTIONS, "carol", request).statusCode()).isEqualTo(409);
        assertThat(payments.takenCents()).isZero();
        assertThat(acceptedBy("carol", "CUSTOMER_TERMS")).containsExactly(german);

        request.put("acceptedTerms", indian);
        assertThat(call("POST", SUBSCRIPTIONS, "carol", request).statusCode()).isEqualTo(201);
        assertThat(acceptedBy("carol", "CUSTOMER_TERMS")).containsExactly(german, indian);
        assertThat(ok("POST", SUBSCRIPTIONS + "/preview", "carol", order())
                        .get("termsToAccept")
                        .isNull())
                .isTrue();

        // The customer keeps what was agreed, whatever the website says later.
        assertThat(mailer.await(email("carol"), "confirmed").text())
                .contains(
                        "DRAFT",
                        indian,
                        legalTexts.current("IN", LegalDocument.CUSTOMER_TERMS).text(),
                        "A. Rao, Grievance Officer",
                        "Poshan Foods, Road 1");
    }

    @Test
    void anOrderIsPaidInRupeesAndLocksByIndianTime() throws Exception {
        customer("carol");
        JsonNode started = subscribe("carol", "card");
        assertThat(started.get("market").asText()).isEqualTo("IN");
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
        assertThat(Instant.parse(week.get("lockAt").asText())).isEqualTo(first.plusDays(2) + "T06:30:00Z");
        assertThat(mailer.await(email("carol"), "week of " + second).text()).contains("12:00");

        goTo(DayOfWeek.WEDNESDAY, "12:00");
        goTo(second.minusDays(5), "11:59");
        assertThat(week("carol", second).get("status").asText()).isEqualTo("OPEN");
        goTo(second.minusDays(5), "12:00");
        assertThat(week("carol", second).get("status").asText()).isEqualTo("LOCKED");
    }

    @Test
    void customersAreToldADayBeforeEachAutomaticPayment() throws Exception {
        LocalDate second = lockSecondWeek();
        LocalDate wednesday = second.minusDays(5);
        LocalDate thursday = second.minusDays(4);

        String notice = mailer.await(email("carol"), "We will charge").text();
        String contract =
                ok("GET", SUBSCRIPTIONS, "carol", null).at("/0/contractNo").asText();
        assertThat(notice)
                .contains(
                        "A. Rao, Grievance Officer",
                        "Poshan AI",
                        "₹100.00",
                        "Thursday",
                        "12:15",
                        contract,
                        "week of " + second);
        JsonNode subscription = ok("GET", SUBSCRIPTIONS, "carol", null).get(0);
        assertThat(subscription.get("nextChargedWeek").asText()).isEqualTo(second.toString());
        assertThat(subscription.get("nextChargeAt").asText()).isEqualTo(thursday + "T06:45:00Z");
        assertThat(subscription.get("payment").isNull()).isTrue();
        assertThat(week("carol", second).get("chargeAt").asText()).isEqualTo(thursday + "T06:45:00Z");

        goTo(wednesday, "18:00");
        goTo(thursday, "12:14");
        assertThat(payments.takenCents()).isEqualTo(10_000);
        goTo(thursday, "12:15");
        assertThat(payments.takenCents()).isEqualTo(20_000);
        assertThat(mailer.await(email("carol"), "Payment received").text()).contains("₹100.00");
        goTo(thursday, "13:00");
        assertThat(payments.takenCents()).isEqualTo(20_000);
        assertThat(mailer.to(email("carol")).stream()
                        .filter(mail -> mail.subject().contains("We will charge")))
                .hasSize(1);
    }

    @Test
    void anotherCardDoesNotBringThePaymentForward() throws Exception {
        LocalDate second = lockSecondWeek();
        ok("POST", SUBSCRIPTIONS + "/" + subscription + "/payment", "carol", Map.of("paymentMethod", "card"));
        ok("POST", SUBSCRIPTIONS + "/" + subscription + "/payment", "carol", new HashMap<>());

        assertThat(payments.takenCents()).isEqualTo(10_000);
        assertThat(week("carol", second).get("status").asText()).isEqualTo("LOCKED");
    }

    @Test
    void theDayCountsFromTheMomentTheNoticeLeft() throws Exception {
        customer("carol");
        subscribe("carol", "card");
        weeklyCycle.run();
        LocalDate second = first.plusWeeks(1);
        goTo(DayOfWeek.WEDNESDAY, "12:00");
        mailer.reachable(false);
        goTo(second.minusDays(5), "12:00");
        eventually(this::aMailHasFailed);
        clock.set(at(second.minusDays(5), "14:00"));
        mailer.reachable(true);
        failedEventPublications.resubmit(ResubmissionOptions.defaults());
        awaitNotice();

        goTo(second.minusDays(4), "14:14");
        assertThat(payments.takenCents()).isEqualTo(10_000);
        goTo(second.minusDays(4), "14:15");
        assertThat(payments.takenCents()).isEqualTo(20_000);
    }

    @Test
    void withoutANoticeNothingIsChargedAndTheSubscriptionGoesOn() throws Exception {
        customer("carol");
        subscribe("carol", "card");
        weeklyCycle.run();
        LocalDate second = first.plusWeeks(1);
        goTo(DayOfWeek.WEDNESDAY, "12:00");
        mailer.reachable(false);
        goTo(second.minusDays(5), "12:00");
        eventually(this::aMailHasFailed);
        goTo(second.minusDays(4), "17:59");
        assertThat(week("carol", second).get("status").asText()).isEqualTo("LOCKED");
        mailer.reachable(true);
        goTo(second.minusDays(4), "18:00");

        assertThat(week("carol", second).get("status").asText()).isEqualTo("UNPAID");
        assertThat(payments.takenCents()).isEqualTo(10_000);
        assertThat(subscriptionStatus("carol")).isEqualTo("ACTIVE");
        mailer.await(email("carol"), "nothing is charged");
        // Too late now: a notice would announce a payment that never comes.
        failedEventPublications.resubmit(ResubmissionOptions.defaults());
        eventually(() -> count("SELECT count(*) FROM platform.event_publication WHERE completion_date IS NULL") == 0);
        assertThat(mailer.to(email("carol"))).noneMatch(mail -> mail.subject().contains("We will charge"));
    }

    @Test
    void whoeverReportsAnAllergyAfterTheNoticeIsNotCharged() throws Exception {
        LocalDate second = lockSecondWeek();
        ok("POST", "/api/v1/me/allergy-report", "carol", null);
        eventually(() -> subscriptionStatus("carol").equals("ENDED"));
        int before = payments.calls();
        goTo(second.minusDays(4), "12:15");

        assertThat(payments.calls()).isEqualTo(before);
        assertThat(week("carol", second).get("status").asText()).isEqualTo("CANCELLED");
        assertThat(week("carol", second).get("meals"))
                .allMatch(meal -> meal.get("status").asText().equals("CANCELLED"));
    }

    @Test
    void aRefusedPaymentIsRetriedBetweenTheAnnouncedTimeAndTheEnd() throws Exception {
        LocalDate thursday = lockSecondWeek().minusDays(4);
        jdbcTemplate.update("UPDATE payment.charge SET payment_method = 'test-declined' WHERE status = 'NEW'");
        int before = payments.calls();
        goTo(thursday, "12:15");
        goTo(thursday, "14:00");
        assertThat(payments.calls() - before).isEqualTo(1);
        goTo(thursday, "14:10");
        goTo(thursday, "16:05");
        assertThat(payments.calls() - before).isEqualTo(3);
        goTo(thursday, "18:00");
        assertThat(subscriptionStatus("carol")).isEqualTo("PAST_DUE");
    }

    /** Carol has a subscription, and its second week, the first that is charged by itself, has just been fixed. */
    private LocalDate lockSecondWeek() throws Exception {
        customer("carol");
        subscription = uuid(subscribe("carol", "card"), "id");
        weeklyCycle.run();
        goTo(DayOfWeek.WEDNESDAY, "12:00");
        LocalDate second = first.plusWeeks(1);
        goTo(second.minusDays(5), "12:00");
        awaitNotice();
        return second;
    }

    private void awaitNotice() throws Exception {
        eventually(() -> count("SELECT count(*) FROM ordering.service_week WHERE charge_from IS NOT NULL") == 1);
    }

    private boolean aMailHasFailed() {
        return count("SELECT count(*) FROM platform.event_publication WHERE status = 'FAILED'") > 0;
    }

    @Test
    void aSubscriptionDoesNotFollowItsCustomerIntoAnotherCountry() throws Exception {
        customer("carol");
        subscribe("carol", "card");
        openAnyway(areaIn("DE", "Esslingen", "70173"));

        LocalDate moved = LocalDate.parse(ok("PUT", "/api/v1/me/addresses", "carol", addressIn("DE", "70173"))
                .get("validFromWeek")
                .asText());
        goTo(DayOfWeek.WEDNESDAY, "12:00"); // The first week is paid already and looked at again when it locks.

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
