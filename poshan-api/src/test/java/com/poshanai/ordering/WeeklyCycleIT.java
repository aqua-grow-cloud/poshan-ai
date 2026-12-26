package com.poshanai.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.OrderingIntegrationTest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class WeeklyCycleIT extends OrderingIntegrationTest {

    private UUID subscription;
    private LocalDate second;

    @BeforeEach
    void subscribed() throws Exception {
        customer("carol");
        subscription = uuid(subscribe("carol", "card"), "id");
        second = first.plusWeeks(1);
        weeklyCycle.run();
    }

    private String url(String action) {
        return SUBSCRIPTIONS + "/" + subscription + "/" + action;
    }

    private void useCard(String method) {
        jdbcTemplate.update("UPDATE ordering.subscription SET payment_method = ?", method);
    }

    /** To the lock of the second week, the first that is not paid in advance. */
    private void lockSecondWeek(String time) {
        goTo(first.plusDays(3), time);
    }

    @Test
    void weeksArePlannedAheadWithoutDuplicates() throws Exception {
        assertThat(week("carol", second).get("meals")).hasSize(10);
        weeklyCycle.run();
        weeklyCycle.run();
        assertThat(count("SELECT count(*) FROM ordering.customer_meal")).isEqualTo(20);
        assertThat(payments.takenCents()).isEqualTo(10_000);
        mailer.await(email("carol"), "week of " + second);
    }

    @Test
    void aSkippedMealIsNotChargedAndASkipCanBeUndone() throws Exception {
        UUID meal = firstMeal("carol", second, "LUNCH");
        String skip = "/api/v1/me/meals/" + meal + "/skip";
        assertThat(ok("POST", skip, "carol", null).get("totalCents").asInt()).isEqualTo(9_100);
        assertThat(ok("DELETE", skip, "carol", null).get("totalCents").asInt()).isEqualTo(10_000);
        assertThat(ok("POST", skip + "-day", "carol", null).get("totalCents").asInt())
                .isEqualTo(8_000);

        goTo(DayOfWeek.THURSDAY, "12:00");
        lockSecondWeek("12:00");
        assertThat(payments.takenCents()).isEqualTo(18_000);
        assertThat(week("carol", second).get("status").asText()).isEqualTo("PAID");
        HttpResponse<String> late = call("DELETE", skip, "carol", null);
        assertThat(late.statusCode()).isEqualTo(409);
        assertThat(late.body()).contains("12:00");
    }

    @Test
    void aMealLeftOutForWantOfADeliveryTimeCannotBeTakenBack() throws Exception {
        UUID breakfast = meal("alice", nutritionist, "Porridge", "BREAKFAST", 500, kitchen, lentils);
        JsonNode plan =
                plan("alice", nutritionist, planBody("Early week", Map.of("BREAKFAST", breakfast, "LUNCH", lunch)));
        release("alice", "PLAN", uuid(plan, "id"), first);
        Map<String, Object> order = order();
        order.put("planId", uuid(plan, "planId"));
        order.put("categories", List.of("BREAKFAST", "LUNCH"));
        order.put("days", List.of("MONDAY"));
        Map<String, Object> leftOut = new HashMap<>(Map.of("weekday", "MONDAY", "category", "BREAKFAST"));
        leftOut.put("mealId", null);
        order.put("choices", List.of(leftOut));
        customer("dave");
        assertThat(trySubscribe("dave", order, 900, "card").statusCode()).isEqualTo(201);
        // Without lunch the paid amount would be enough for the breakfast.
        ok("POST", "/api/v1/me/meals/" + firstMeal("dave", first, "LUNCH") + "/skip", "dave", null);

        HttpResponse<String> answer =
                call("DELETE", "/api/v1/me/meals/" + firstMeal("dave", first, "BREAKFAST") + "/skip", "dave", null);

        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(409);
    }

    @Test
    void whatIsSkippedInThePaidFirstWeekComesBackOnceAtTheLock() throws Exception {
        UUID meal = firstMeal("carol", first, "DINNER");
        ok("POST", "/api/v1/me/meals/" + meal + "/skip", "carol", null);
        goTo(DayOfWeek.THURSDAY, "12:00");
        weeklyCycle.run();
        assertThat(count("SELECT sum(amount_cents) FROM payment.refund")).isEqualTo(1_100);
        assertThat(count("SELECT refunded_cents FROM payment.charge WHERE amount_cents = 10000"))
                .isEqualTo(1_100);
        assertThat(week("carol", first).get("status").asText()).isEqualTo("PAID");
    }

    @Test
    void aSwapFollowsThePlanAndThePaidWeekCannotGetDearer() throws Exception {
        UUID meal = firstMeal("carol", second, "DINNER");
        String base = "/api/v1/me/meals/" + meal;
        assertThat(ok("GET", base + "/swaps", "carol", null).at("/0/name").asText())
                .isEqualTo("Lentil stew");
        assertThat(status("POST", base + "/swap", "carol", Map.of("mealId", lunch)))
                .isEqualTo(409);
        assertThat(ok("POST", base + "/swap", "carol", Map.of("mealId", dinnerSwap))
                        .get("totalCents")
                        .asInt())
                .isEqualTo(9_900);

        jdbcTemplate.update("UPDATE offering.meal SET price_cents = 1500 WHERE id = ?", dinnerSwap);
        UUID paid = firstMeal("carol", first, "DINNER");
        assertThat(status("POST", "/api/v1/me/meals/" + paid + "/swap", "carol", Map.of("mealId", dinnerSwap)))
                .isEqualTo(409);
        // The open week follows the new price, and the choice stays.
        goTo(DayOfWeek.THURSDAY, "12:00");
        lockSecondWeek("12:00");
        assertThat(payments.takenCents()).isEqualTo(10_000 + 10_400);
    }

    @Test
    void theChargeRunsOnceHoweverOftenTheJobRuns() throws Exception {
        goTo(DayOfWeek.THURSDAY, "12:00");
        useCard("test-lost-answer");
        lockSecondWeek("12:00");
        assertThat(week("carol", second).get("status").asText()).isEqualTo("LOCKED");
        weeklyCycle.run();
        weeklyCycle.run();
        assertThat(week("carol", second).get("status").asText()).isEqualTo("PAID");
        assertThat(payments.takenCents()).isEqualTo(20_000);
        assertThat(count("SELECT count(*) FROM payment.invoice WHERE kind = 'INVOICE'"))
                .isEqualTo(2);
    }

    @Test
    void twoRunsAtTheSameMomentChargeOnce() throws Exception {
        goTo(DayOfWeek.THURSDAY, "12:00");
        clock.set(at(first.plusDays(3), "12:00"));
        try (ExecutorService threads = Executors.newFixedThreadPool(4)) {
            List<Future<?>> runs = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                runs.add(threads.submit(weeklyCycle::run));
            }
            for (Future<?> run : runs) {
                run.get();
            }
        }
        weeklyCycle.run();
        assertThat(payments.takenCents()).isEqualTo(20_000);
        assertThat(count("SELECT count(*) FROM payment.charge")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM payment.invoice WHERE kind = 'INVOICE'"))
                .isEqualTo(2);
    }

    @Test
    void aRefusedPaymentIsRetriedTwiceThenTheWeekIsGivenUp() throws Exception {
        goTo(DayOfWeek.THURSDAY, "12:00");
        useCard("test-declined");
        int before = payments.calls();
        lockSecondWeek("12:00");
        lockSecondWeek("13:00");
        assertThat(payments.calls() - before).isEqualTo(1);
        mailer.await(email("carol"), "did not go through");
        lockSecondWeek("14:00");
        lockSecondWeek("16:00");
        lockSecondWeek("16:30");
        assertThat(payments.calls() - before).isEqualTo(3);
        lockSecondWeek("18:00");
        JsonNode week = week("carol", second);
        assertThat(week.get("status").asText()).isEqualTo("UNPAID");
        assertThat(week.get("meals"))
                .allMatch(meal -> meal.get("status").asText().equals("CANCELLED"));
        assertThat(subscriptionStatus("carol")).isEqualTo("PAST_DUE");
        // The paid first week goes on, nothing further is charged.
        assertThat(week("carol", first).get("status").asText()).isEqualTo("PAID");
        goTo(second.plusDays(3), "12:00");
        assertThat(payments.takenCents()).isEqualTo(10_000);

        ok("POST", url("payment"), "carol", Map.of("paymentMethod", "card"));
        assertThat(subscriptionStatus("carol")).isEqualTo("ACTIVE");
    }

    @Test
    void anotherCardPaysTheLockedWeekAtOnce() throws Exception {
        goTo(DayOfWeek.THURSDAY, "12:00");
        useCard("test-declined");
        lockSecondWeek("12:00");
        ok("POST", url("payment"), "carol", Map.of("paymentMethod", "card"));
        assertThat(week("carol", second).get("status").asText()).isEqualTo("PAID");
    }

    @Test
    void anUnreachableProviderIsAskedAgainUntilAPersonDecides() throws Exception {
        goTo(DayOfWeek.THURSDAY, "12:00");
        payments.reachable(false);
        lockSecondWeek("12:00");
        lockSecondWeek("18:30");
        assertThat(week("carol", second).get("status").asText()).isEqualTo("LOCKED");
        String open = "/api/v1/operator/undecided-payments";
        assertThat(status("GET", open, "dave", null)).isEqualTo(403);
        permit("dave", "FINANCE");
        UUID week = uuid(ok("GET", open, "dave", null).get(0), "serviceWeekId");
        payments.reachable(true);
        ok("POST", open + "/" + week + "/give-up", "dave", null);
        assertThat(week("carol", second).get("status").asText()).isEqualTo("UNPAID");
        assertThat(payments.takenCents()).isEqualTo(10_000);
    }

    @Test
    void aPausedWeekIsNeitherPlannedNorCharged() throws Exception {
        assertThat(status(
                        "PUT",
                        url("pause"),
                        "carol",
                        Map.of("from", first.minusWeeks(1).toString(), "until", second.toString())))
                .isEqualTo(409);
        assertThat(status(
                        "PUT",
                        url("pause"),
                        "carol",
                        Map.of(
                                "from",
                                second.toString(),
                                "until",
                                second.plusWeeks(9).toString())))
                .isEqualTo(409);
        JsonNode paused = ok(
                "PUT",
                url("pause"),
                "carol",
                Map.of("from", second.toString(), "until", second.plusWeeks(1).toString()));
        assertThat(paused.get("status").asText()).isEqualTo("PAUSED");
        assertThat(paused.get("nextChargedWeek").asText())
                .isEqualTo(second.plusWeeks(1).toString());
        assertThat(ok("GET", "/api/v1/me/weeks/" + second, "carol", null)).isEmpty();

        goTo(DayOfWeek.THURSDAY, "12:00");
        lockSecondWeek("12:00");
        assertThat(payments.takenCents()).isEqualTo(10_000);
        mailer.await(email("carol"), "pause ends soon");
        assertThat(subscriptionStatus("carol")).isEqualTo("ACTIVE");
        goTo(second.plusDays(3), "12:00");
        assertThat(payments.takenCents()).isEqualTo(20_000);
    }

    @Test
    void resumingEarlyStartsWithTheNextOpenWeek() throws Exception {
        ok(
                "PUT",
                url("pause"),
                "carol",
                Map.of("from", second.toString(), "until", second.plusWeeks(4).toString()));
        ok("DELETE", url("pause"), "carol", null);
        weeklyCycle.run();
        assertThat(week("carol", second).get("meals")).hasSize(10);
    }

    @Test
    void aRefundedWeekStaysCancelledWhenThePauseEndsEarly() throws Exception {
        ok(
                "PUT",
                url("pause"),
                "carol",
                Map.of("from", first.toString(), "until", second.plusWeeks(1).toString()));
        assertThat(count("SELECT sum(refunded_cents) FROM payment.charge")).isEqualTo(10_000);

        JsonNode resumed = ok("DELETE", url("pause"), "carol", null);
        weeklyCycle.run();

        assertThat(resumed.get("nextChargedWeek").asText()).isEqualTo(second.toString());
        assertThat(week("carol", first).get("status").asText()).isEqualTo("CANCELLED");
        assertThat(week("carol", second).get("meals")).hasSize(10);
        assertThat(mailer.await(email("carol"), "goes on").text()).contains("week of " + second);
    }

    @Test
    void anInvoiceNamesTheMealsInPlainWords() throws Exception {
        JsonNode lines = ok("GET", "/api/v1/me/invoices", "carol", null).at("/0/lines");
        assertThat(lines.toString()).contains(", lunch").doesNotContain("LUNCH");
    }

    @Test
    void cancellingBeforeTheLockChargesNothingMore() throws Exception {
        goTo(DayOfWeek.THURSDAY, "12:00");
        JsonNode cancelled = ok("POST", url("cancellation"), "carol", null);
        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLING");
        assertThat(cancelled.get("endWeek").asText()).isEqualTo(second.toString());
        assertThat(week("carol", first).get("status").asText()).isEqualTo("PAID");
        lockSecondWeek("12:00");
        assertThat(payments.takenCents()).isEqualTo(10_000);
        goTo(second, "08:00");
        assertThat(subscriptionStatus("carol")).isEqualTo("ENDED");
        mailer.await(email("carol"), "cancelled");
    }

    @Test
    void cancellingAnOpenPaidWeekReturnsTheMoneyInFull() throws Exception {
        ok("POST", url("cancellation"), "carol", null);
        assertThat(count("SELECT refunded_cents FROM payment.charge")).isEqualTo(10_000);
    }

    @Test
    void anybodyCanCancelWithoutSigningIn() throws Exception {
        String contract =
                ok("GET", SUBSCRIPTIONS, "carol", null).at("/0/contractNo").asText();
        HttpResponse<String> response = postWithoutSignIn(
                "/api/v1/cancellations",
                jsonMapper.writeValueAsString(
                        Map.of("name", "Carol", "email", email("carol"), "contractNo", contract.toLowerCase())));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(json(response).get("status").asText()).isEqualTo("APPLIED");
        assertThat(subscriptionStatus("carol")).isEqualTo("CANCELLING");
        assertThat(get("/api/v1/cancellations/" + uuid(json(response), "id")).body())
                .contains(contract);
    }

    @Test
    void anUnmatchedCancellationIsCheckedAndCountsFromItsArrival() throws Exception {
        goTo(DayOfWeek.THURSDAY, "12:00");
        clock.set(at(first.plusDays(3), "11:00"));
        HttpResponse<String> response = postWithoutSignIn(
                "/api/v1/cancellations",
                jsonMapper.writeValueAsString(
                        Map.of("name", "Carol", "email", "typo@poshan.test", "contractNo", "AAAA")));
        UUID id = uuid(json(response), "id");
        assertThat(json(response).get("status").asText()).isEqualTo("IN_CHECK");
        // The week is locked and paid before support finds the contract.
        lockSecondWeek("12:00");
        assertThat(payments.takenCents()).isEqualTo(20_000);

        String decision = "/api/v1/operator/cancellations/" + id + "/decision";
        String contract =
                ok("GET", SUBSCRIPTIONS, "carol", null).at("/0/contractNo").asText();
        assertThat(status("POST", decision, "dave", Map.of("contractNo", contract)))
                .isEqualTo(403);
        permit("dave", "SUPPORT");
        ok("POST", decision, "dave", Map.of("contractNo", contract));
        assertThat(count("SELECT sum(refunded_cents) FROM payment.charge")).isEqualTo(10_000);
        assertThat(week("carol", second).get("meals"))
                .allMatch(meal -> meal.get("status").asText().equals("CANCELLED"));
    }

    @Test
    void aReportedAllergyStopsEverythingAtOnce() throws Exception {
        goTo(DayOfWeek.THURSDAY, "12:00");
        ok("POST", "/api/v1/me/allergy-report", "carol", null);
        eventually(() -> subscriptionStatus("carol").equals("ENDED"));
        assertThat(week("carol", first).get("meals"))
                .allMatch(meal -> meal.get("status").asText().equals("CANCELLED"));
        assertThat(count("SELECT sum(refunded_cents) FROM payment.charge")).isEqualTo(10_000);
        assertThat(trySubscribe("carol", order(), 10_000, "card").statusCode()).isEqualTo(409);
    }

    @Test
    void aBlockedRecipeStopsLockedMealsAndRefundsThem() throws Exception {
        goTo(DayOfWeek.THURSDAY, "12:00");
        UUID version = jdbcTemplate.queryForObject(
                "SELECT recipe_version_id FROM ordering.customer_meal WHERE meal_id = ? LIMIT 1", UUID.class, lunch);
        permit("dave", "RECALL");
        ok("POST", "/api/v1/operator/recipe-versions/" + version + "/safety-block", "dave", Map.of("reason", "Glass"));
        eventually(() -> count(
                        "SELECT count(*) FROM ordering.customer_meal WHERE status = 'CANCELLED'"
                                + " AND meal_id = ? AND service_date < ?",
                        lunch,
                        second)
                == 5);
        assertThat(count("SELECT refunded_cents FROM payment.charge")).isEqualTo(4_500);
        mailer.await(email("carol"), "will not come");
    }

    @Test
    void newWishesChangeOpenWeeksByThemselves() throws Exception {
        ok("PUT", "/api/v1/me/dietary-profile", "carol", wishes("VEGAN"));
        eventually(() -> count(
                        "SELECT count(*) FROM ordering.customer_meal WHERE meal_id = ?"
                                + " AND status = 'SCHEDULED' AND service_date >= ?",
                        dinner,
                        second)
                == 0);
        assertThat(week("carol", second).get("totalCents").asInt()).isEqualTo(9_500);
    }

    @Test
    void aRetiredPlanEndsTheSubscriptionInsteadOfMovingIt() throws Exception {
        ok(
                "POST",
                "/api/v1/plans/" + planId + "/retirement",
                "alice",
                Map.of("from", first.plusWeeks(3).toString()));
        eventually(() -> subscriptionStatus("carol").equals("CANCELLING"));
        assertThat(ok("GET", SUBSCRIPTIONS, "carol", null).at("/0/endWeek").asText())
                .isEqualTo(first.plusWeeks(3).toString());
    }

    @Test
    void customersCannotReachEachOther() throws Exception {
        customer("dave");
        UUID meal = firstMeal("carol", second, "LUNCH");
        for (String path : List.of("skip", "skip-day")) {
            assertThat(status("POST", "/api/v1/me/meals/" + meal + "/" + path, "dave", null))
                    .isEqualTo(404);
        }
        assertThat(status("GET", "/api/v1/me/meals/" + meal + "/swaps", "dave", null))
                .isEqualTo(404);
        assertThat(status("POST", "/api/v1/me/meals/" + meal + "/swap", "dave", Map.of("mealId", dinnerSwap)))
                .isEqualTo(404);
        assertThat(status("POST", url("cancellation"), "dave", null)).isEqualTo(404);
        assertThat(status("DELETE", url("pause"), "dave", null)).isEqualTo(404);
        assertThat(status(
                        "PUT",
                        url("pause"),
                        "dave",
                        Map.of(
                                "from",
                                second.toString(),
                                "until",
                                second.plusWeeks(1).toString())))
                .isEqualTo(404);
        assertThat(ok("GET", "/api/v1/me/weeks/" + second, "dave", null)).isEmpty();
        assertThat(ok("GET", SUBSCRIPTIONS, "dave", null)).isEmpty();
        assertThat(get(SUBSCRIPTIONS).statusCode()).isEqualTo(401);
    }
}
