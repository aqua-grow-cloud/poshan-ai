package com.poshanai.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.OrderingIntegrationTest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class CheckoutIT extends OrderingIntegrationTest {

    private JsonNode preview(String user, Map<String, Object> order) throws Exception {
        return ok("POST", SUBSCRIPTIONS + "/preview", user, order);
    }

    @Test
    void theOrderPageShowsPriceRenewalAndCancellationBeforePaying() throws Exception {
        customer("carol");
        JsonNode preview = preview("carol", order());
        assertThat(preview.get("payable").asBoolean()).isTrue();
        assertThat(preview.get("totalCents").asInt()).isEqualTo(10_000);
        assertThat(preview.get("renewsWeekly").asBoolean()).isTrue();
        assertThat(preview.get("cancelBy").asText())
                .isEqualTo(at(first.plusDays(3), "12:00").toString());
        // 7 % contained in 100 euros.
        assertThat(preview.at("/taxes/0/taxCents").asInt()).isEqualTo(654);
        assertThat(count("SELECT count(*) FROM ordering.subscription")).isZero();
    }

    @Test
    void aPaidOrderIsScheduledAndConfirmed() throws Exception {
        customer("carol");
        JsonNode subscription = subscribe("carol", "card");
        assertThat(subscription.get("status").asText()).isEqualTo("ACTIVE");
        JsonNode week = week("carol", first);
        assertThat(week.get("meals")).hasSize(10);
        assertThat(week.get("meals"))
                .allMatch(meal -> meal.get("status").asText().equals("SCHEDULED"));
        assertThat(week.get("paid").asBoolean()).isTrue();
        assertThat(week.at("/meals/0/kitchen").isNull()).isTrue();
        assertThat(week.at("/meals/0/details/nutritionist/name").asText()).isEqualTo("Alice Nutrition");
        assertThat(payments.takenCents()).isEqualTo(10_000);
        assertThat(mailer.await(email("carol"), "confirmed").text())
                .contains(subscription.get("contractNo").asText());

        JsonNode invoice = ok("GET", "/api/v1/me/invoices", "carol", null).get(0);
        assertThat(invoice.get("lines")).hasSize(10);
        assertThat(invoice.get("totalCents").asInt()).isEqualTo(10_000);
        assertThat(invoice.at("/taxes/0/taxCents").asInt()).isEqualTo(654);
        assertThat(invoice.at("/taxes/0/shares/0/name").asText()).isEqualTo("VAT");
        assertThat(invoice.get("number").asText()).matches("DE-\\d{4}-\\d{7}");
        assertThat(invoice.get("place").isNull()).isTrue();
        assertThat(ok("GET", "/api/v1/me/invoices", "dave", null)).isEmpty();
    }

    @Test
    void aPlanOfAnotherMarketCannotBeOrdered() throws Exception {
        customer("carol");
        jdbcTemplate.update("UPDATE partner.organisation SET market = 'IN' WHERE id = ?", nutritionist);
        assertThat(preview("carol", order()).get("blockers").toString()).contains("another country");
        assertThat(trySubscribe("carol", order(), 10_000, "card").statusCode()).isEqualTo(409);
        assertThat(payments.calls()).isZero();
    }

    @Test
    void nobodyWithAnAllergyCanPay() throws Exception {
        ok("PUT", "/api/v1/me/addresses", "carol", address("70173"));
        ok("PUT", "/api/v1/me/dietary-profile", "carol", wishes(null));
        assertThat(preview("carol", order()).get("blockers").toString()).contains("allergy");
        assertThat(trySubscribe("carol", order(), 10_000, "card").statusCode()).isEqualTo(409);
        assertThat(payments.calls()).isZero();
        assertThat(count("SELECT count(*) FROM ordering.subscription")).isZero();
    }

    @Test
    void conflictsAreSolvedBeforePayment() throws Exception {
        customer("carol");
        ok("PUT", "/api/v1/me/dietary-profile", "carol", wishes(null, ghee));
        JsonNode preview = preview("carol", order());
        assertThat(preview.get("payable").asBoolean()).isFalse();
        assertThat(preview.get("cells"))
                .filteredOn(cell -> !cell.get("problem").isNull())
                .hasSize(5)
                .allMatch(cell -> cell.get("problem").asText().equals("WISHES"))
                .allMatch(cell -> cell.get("swaps").size() == 1);
        assertThat(trySubscribe("carol", order(), 10_000, "card").statusCode()).isEqualTo(409);

        List<Map<String, Object>> choices = new ArrayList<>();
        for (String day : List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY")) {
            choices.add(Map.of("weekday", day, "category", "DINNER", "mealId", dinnerSwap));
        }
        choices.add(Map.of("weekday", "FRIDAY", "category", "DINNER"));
        Map<String, Object> order = order();
        order.put("choices", choices);
        // Five lunches at 9 and four stews at 10 euros.
        HttpResponse<String> response = trySubscribe("carol", order, 8_500, "card");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(count(
                        "SELECT count(*) FROM ordering.customer_meal WHERE recipe_id ="
                                + " (SELECT recipe_id FROM offering.meal WHERE id = ?)",
                        dinner))
                .isZero();
    }

    @Test
    void everyMealNeedsAWindowBeforeItIsEaten() throws Exception {
        customer("carol");
        UUID porridge = meal("alice", nutritionist, "Porridge", "BREAKFAST", 500, kitchen, lentils);
        JsonNode plan =
                plan("alice", nutritionist, planBody("Breakfasts", Map.of("BREAKFAST", porridge, "LUNCH", lunch)));
        release("alice", "PLAN", uuid(plan, "id"), first);
        Map<String, Object> order = order();
        order.put("planId", uuid(plan, "planId"));
        order.put("categories", List.of("BREAKFAST", "LUNCH"));
        JsonNode midday = preview("carol", order);
        assertThat(midday.get("payable").asBoolean()).isFalse();
        assertThat(midday.toString()).contains("NO_WINDOW");

        order.put("windows", List.of("MORNING", "MIDDAY"));
        JsonNode both = preview("carol", order);
        assertThat(both.get("payable").asBoolean()).isTrue();
        assertThat(both.get("deliveries").asInt()).isEqualTo(10);
        assertThat(both.get("cells"))
                .allMatch(cell -> cell.get("window")
                        .asText()
                        .equals(cell.get("category").asText().equals("BREAKFAST") ? "MORNING" : "MIDDAY"));
    }

    @Test
    void aChangedPriceOrAClosedWeekIsNotCharged() throws Exception {
        customer("carol");
        assertThat(trySubscribe("carol", order(), 9_999, "card").statusCode()).isEqualTo(409);
        clock.set(at(first.minusDays(4), "12:00"));
        assertThat(trySubscribe("carol", order(), 10_000, "card").statusCode()).isEqualTo(409);
        assertThat(payments.calls()).isZero();
    }

    @Test
    void theOpenWeeksMoveOnWhenOneIsLocked() throws Exception {
        String startWeeks = SUBSCRIPTIONS + "/start-weeks";
        assertThat(ok("GET", startWeeks, "carol", null)).isEmpty(); // Without an address nobody knows the clock.

        customer("carol");
        assertThat(ok("GET", startWeeks, "carol", null).toString())
                .isEqualTo("[\"%s\",\"%s\",\"%s\"]".formatted(first, first.plusWeeks(1), first.plusWeeks(2)));

        goTo(DayOfWeek.THURSDAY, "12:00");
        assertThat(ok("GET", startWeeks, "carol", null).get(0).asText())
                .isEqualTo(first.plusWeeks(1).toString());
        assertThat(get(startWeeks).statusCode()).isEqualTo(401);
    }

    @Test
    void onlyOneSubscriptionAtATime() throws Exception {
        customer("carol");
        subscribe("carol", "card");
        assertThat(trySubscribe("carol", order(), 10_000, "card").statusCode()).isEqualTo(409);
        assertThat(payments.takenCents()).isEqualTo(10_000);
    }

    @Test
    void anUnpaidOrderEndsAfterThirtyMinutes() throws Exception {
        customer("carol");
        JsonNode refused = subscribe("carol", "test-declined");
        assertThat(refused.get("status").asText()).isEqualTo("PENDING_PAYMENT");
        assertThat(refused.at("/payment/status").asText()).isEqualTo("DECLINED");
        assertThat(ok("GET", "/api/v1/me/weeks/" + first, "carol", null)).isEmpty();

        clock.set(clock.instant().plus(Duration.ofMinutes(29)));
        weeklyCycle.run();
        assertThat(subscriptionStatus("carol")).isEqualTo("PENDING_PAYMENT");
        clock.set(clock.instant().plus(Duration.ofMinutes(2)));
        weeklyCycle.run();
        assertThat(subscriptionStatus("carol")).isEqualTo("ENDED");
        assertThat(payments.takenCents()).isZero();
        subscribe("carol", "card");
    }

    @Test
    void anotherCardOrTheBanksConfirmationFinishesTheOrder() throws Exception {
        customer("carol");
        UUID id = uuid(subscribe("carol", "test-declined"), "id");
        JsonNode action =
                ok("POST", SUBSCRIPTIONS + "/" + id + "/payment", "carol", Map.of("paymentMethod", "test-action"));
        assertThat(action.at("/payment/status").asText()).isEqualTo("ACTION_REQUIRED");
        assertThat(action.at("/payment/actionUrl").asText()).startsWith("https://bank.example/");
        assertThat(status("POST", SUBSCRIPTIONS + "/" + id + "/payment", "dave", Map.of()))
                .isEqualTo(404);
        payments.customerConfirms();
        assertThat(ok("POST", SUBSCRIPTIONS + "/" + id + "/payment", "carol", Map.of())
                        .get("status")
                        .asText())
                .isEqualTo("ACTIVE");
    }

    @Test
    void aLostAnswerNeverChargesTwiceAndNeverLosesTheOrder() throws Exception {
        customer("carol");
        JsonNode order = subscribe("carol", "test-lost-answer");
        assertThat(order.get("status").asText()).isEqualTo("PENDING_PAYMENT");
        // The customer walks away. When time is over, we find out that the money had been taken.
        clock.set(clock.instant().plus(Duration.ofMinutes(31)));
        weeklyCycle.run();
        assertThat(subscriptionStatus("carol")).isEqualTo("ACTIVE");
        assertThat(payments.takenCents()).isEqualTo(10_000);
        assertThat(week("carol", first).get("meals")).hasSize(10);
    }
}
