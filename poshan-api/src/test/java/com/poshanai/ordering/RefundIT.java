package com.poshanai.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.payment.RefundService;
import com.poshanai.support.OrderingIntegrationTest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

class RefundIT extends OrderingIntegrationTest {

    @Autowired
    private MealProgressService mealProgressService;

    @Autowired
    private RefundService refundService;

    private UUID meal;

    @BeforeEach
    void paidWeek() throws Exception {
        customer("carol");
        subscribe("carol", "card");
        goTo(DayOfWeek.THURSDAY, "12:00");
        meal = firstMeal("carol", first, "LUNCH");
    }

    private void deliver() {
        List<UUID> ids = List.of(meal);
        mealProgressService.assigned(ids);
        mealProgressService.accepted(ids, kitchen);
        mealProgressService.inPreparation(ids);
        mealProgressService.packed(ids);
        mealProgressService.outForDelivery(ids, new OnTheWay("DE", "Test", clock.instant(), "1234"), true);
        mealProgressService.delivered(ids);
    }

    private HttpResponse<String> report(String user, String contentType, byte[] photo) throws Exception {
        return uploadTo(user, "/api/v1/me/meals/" + meal + "/problem?description=Cold", contentType, photo);
    }

    @Test
    void aFailedMealIsRefundedOnceWithoutARequest() throws Exception {
        List<UUID> ids = List.of(meal);
        mealProgressService.cancel(ids, MealReason.NO_KITCHEN);
        mealProgressService.cancel(ids, MealReason.NO_KITCHEN);
        assertThat(count("SELECT count(*) FROM payment.refund")).isEqualTo(1);
        jdbcTemplate.update("UPDATE payment.invoice SET tax_shares = 'Old VAT'");
        payments.reachable(false);
        refundService.payOut();
        assertThat(payments.returnedCents()).isZero();
        payments.reachable(true);
        refundService.payOut();
        refundService.payOut();
        assertThat(payments.returnedCents()).isEqualTo(900);
        mailer.await(email("carol"), "Your refund");
        JsonNode note = ok("GET", "/api/v1/me/invoices", "carol", null).get(0);
        assertThat(note.get("kind").asText()).isEqualTo("CREDIT_NOTE");
        assertThat(note.get("totalCents").asInt()).isEqualTo(-900);
        JsonNode invoice = ok("GET", "/api/v1/me/invoices", "carol", null).get(1);
        assertThat(note.at("/taxes/0/shares/0/name").asText())
                .as("a credit note takes back the taxes its invoice named")
                .isEqualTo("Old VAT");
        assertThat(note.at("/corrects/number").asText())
                .isEqualTo(invoice.get("number").asText());
        assertThat(counted(note)).as("no gap between two papers").isEqualTo(counted(invoice) + 1);
        assertThat(note.at("/corrects/issuedAt")).isEqualTo(invoice.get("issuedAt"));
    }

    @Test
    void theDeliveryFeeIsSharedAndNeverMoreThanPaidGoesBack() throws Exception {
        jdbcTemplate.update("UPDATE ordering.service_week SET delivery_fee_cents = 301");
        mealProgressService.cancel(List.of(meal), MealReason.NO_KITCHEN);
        // Lunch and dinner travel together: half of the fee, rounded up.
        assertThat(count("SELECT refunded_cents FROM payment.charge")).isEqualTo(900 + 151);
        List<UUID> all = jdbcTemplate.queryForList("SELECT id FROM ordering.customer_meal", UUID.class);
        mealProgressService.cancel(all, MealReason.NO_KITCHEN);
        assertThat(count("SELECT refunded_cents FROM payment.charge")).isEqualTo(10_000);
    }

    @Test
    void anAbsentCustomerStillPays() {
        List<UUID> ids = List.of(meal);
        mealProgressService.assigned(ids);
        mealProgressService.accepted(ids, kitchen);
        mealProgressService.inPreparation(ids);
        mealProgressService.packed(ids);
        mealProgressService.outForDelivery(ids, new OnTheWay("DE", "Test", clock.instant(), "1234"), true);
        mealProgressService.failed(ids, MealReason.CUSTOMER_ABSENT);
        assertThat(count("SELECT count(*) FROM payment.refund")).isZero();
    }

    @Test
    void aProblemIsReportedInTimeAndDecidedBySupport() throws Exception {
        assertThat(report("carol", "application/pdf", PDF).statusCode()).isEqualTo(409);
        deliver();
        mailer.await(email("carol"), "have arrived");
        assertThat(report("dave", "application/pdf", PDF).statusCode()).isEqualTo(404);
        assertThat(report("carol", "image/png", "<svg>".getBytes()).statusCode())
                .isEqualTo(400);
        UUID problem = uuid(json(report("carol", "application/pdf", PDF)), "id");
        assertThat(report("carol", "application/pdf", PDF).statusCode()).isEqualTo(409);

        String decision = "/api/v1/operator/meal-problems/" + problem + "/decision";
        Map<String, Object> half = Map.of("refundPercent", 50, "answer", "Sorry");
        assertThat(status("POST", decision, "dave", half)).isEqualTo(403);
        permit("dave", "SUPPORT");
        ok("POST", decision, "dave", half);
        assertThat(status("POST", decision, "dave", half)).isEqualTo(409);
        assertThat(count("SELECT refunded_cents FROM payment.charge")).isEqualTo(450);
    }

    @Test
    void afterADayItIsTooLateToReport() throws Exception {
        deliver();
        clock.set(clock.instant().plus(Duration.ofHours(25)));
        assertThat(report("carol", "application/pdf", PDF).statusCode()).isEqualTo(409);
    }

    @Test
    void aLargeRefundByStaffNeedsASecondPerson() throws Exception {
        deliver();
        UUID problem = uuid(json(report("carol", "application/pdf", PDF)), "id");
        jdbcTemplate.update("UPDATE ordering.customer_meal SET price_cents = 6000 WHERE id = ?", meal);
        permit("dave", "SUPPORT", "FINANCE");
        permit("operator", "FINANCE");
        ok(
                "POST",
                "/api/v1/operator/meal-problems/" + problem + "/decision",
                "dave",
                Map.of("refundPercent", 100, "answer", "Sorry"));
        refundService.payOut();
        assertThat(payments.returnedCents()).isZero();
        UUID refund = uuid(ok("GET", "/api/v1/operator/refunds", "dave", null).get(0), "id");
        String decision = "/api/v1/operator/refunds/" + refund + "/decision";
        assertThat(status("POST", decision, "dave", Map.of("approve", true))).isEqualTo(403);
        assertThat(status("POST", decision, "alice", Map.of("approve", true))).isEqualTo(403);
        ok("POST", decision, "operator", Map.of("approve", true));
        refundService.payOut();
        assertThat(payments.returnedCents()).isEqualTo(6_000);
    }

    private static int counted(JsonNode invoice) {
        String number = invoice.get("number").asText();
        return Integer.parseInt(number.substring(number.lastIndexOf('-') + 1));
    }
}
