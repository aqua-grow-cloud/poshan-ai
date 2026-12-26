package com.poshanai.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.identity.ConsentTexts;
import com.poshanai.market.LegalDocument;
import com.poshanai.ordering.WeeklyCycle;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * An open area with a nutritionist (alice), a kitchen (bob) and a published plan with lunch at 9 euros and dinner at
 * 11 euros every day. It is Tuesday morning; the week of {@link #first} locks on Thursday.
 */
public abstract class OrderingIntegrationTest extends CommercialIntegrationTest {

    protected static final String SUBSCRIPTIONS = "/api/v1/me/subscriptions";

    @Autowired
    protected TestPaymentProvider payments;

    @Autowired
    protected WeeklyCycle weeklyCycle;

    protected UUID area;
    protected UUID nutritionist;
    protected UUID kitchenOrganisation;
    protected UUID kitchen;
    protected UUID lentils;
    protected UUID ghee;
    protected UUID lunch;
    protected UUID dinner;
    protected UUID dinnerSwap;
    protected UUID planId;
    protected LocalDate first;

    @BeforeEach
    void openForBusiness() throws Exception {
        payments.clear();
        jdbcTemplate.update("DELETE FROM identity.consent_record");
        LocalDate tuesday =
                LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(1);
        clock.set(at(tuesday, "10:00"));
        first = monday(1);
        area = area("Stuttgart", postcode());
        openAnyway(area);
        nutritionist = approvedOrganisation("alice", "NUTRITIONIST", "Alice Nutrition");
        kitchenOrganisation = organisation("bob", "KITCHEN", "Bob Kitchens");
        kitchen = approvedKitchen("bob", kitchenOrganisation, "Bob Kitchen", postcode());
        kitchenCanCook("bob", kitchen, 100, "VEGAN", "VEGETARIAN");
        payRate(kitchenOrganisation, "PORTION_COOKED", 400);
        lentils = ingredient("Test lentils", "VEGAN");
        ghee = ingredient("Test ghee", "VEGETARIAN", "MILK");
        lunch = meal("alice", nutritionist, "Dal", "LUNCH", 900, kitchen, lentils);
        dinner = meal("alice", nutritionist, "Ghee rice", "DINNER", 1100, kitchen, ghee);
        dinnerSwap = meal("alice", nutritionist, "Lentil stew", "DINNER", 1000, kitchen, lentils);
        Map<String, Object> body = planBody("Lentil week", Map.of("LUNCH", lunch, "DINNER", dinner));
        List<Object> slots = new ArrayList<>((List<?>) body.get("slots"));
        for (DayOfWeek day : DayOfWeek.values()) {
            slots.add(
                    Map.of("week", 1, "weekday", day.name(), "category", "DINNER", "option", 1, "mealId", dinnerSwap));
        }
        body.put("slots", slots);
        JsonNode plan = plan("alice", nutritionist, body);
        release("alice", "PLAN", uuid(plan, "id"), first);
        planId = uuid(plan, "planId");
    }

    /** Open every day, every category. The usual buffer of 10 % stays free. */
    protected Map<String, Object> kitchenSetup(int portions, String... diets) {
        List<Object> hours = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            hours.add(Map.of("weekday", day.name(), "opens", "07:00", "closes", "18:00"));
        }
        return new HashMap<>(Map.of(
                "dailyPortions", portions,
                "hours", hours,
                "categories",
                        List.of(
                                Map.of("category", "BREAKFAST"),
                                Map.of("category", "MORNING_DRINK"),
                                Map.of("category", "LUNCH"),
                                Map.of("category", "AFTERNOON_SNACK"),
                                Map.of("category", "DINNER")),
                "cuisines", List.of(),
                "diets", List.of(diets),
                "days", List.of()));
    }

    protected void kitchenCanCook(String owner, UUID kitchenId, int portions, String... diets) throws Exception {
        ok("PUT", "/api/v1/kitchens/" + kitchenId + "/setup", owner, kitchenSetup(portions, diets));
    }

    protected void payRate(UUID organisationId, String kind, int cents) throws Exception {
        permit("operator", "FINANCE");
        ok(
                "POST",
                "/api/v1/operator/organisations/" + organisationId + "/rates",
                "operator",
                Map.of("kind", kind, "amountCents", cents, "validFrom", "2026-01-01"));
    }

    protected String postcode() {
        return "70173";
    }

    protected ZoneId zone() {
        return ZoneId.of("Europe/Berlin");
    }

    protected Instant at(LocalDate day, String time) {
        return day.atTime(LocalTime.parse(time)).atZone(zone()).toInstant();
    }

    /** Moves the clock to a day of the week before the first service week and runs the timed work. */
    protected void goTo(DayOfWeek day, String time) {
        goTo(first.minusWeeks(1).with(TemporalAdjusters.nextOrSame(day)), time);
    }

    protected void goTo(LocalDate day, String time) {
        clock.set(at(day, time));
        weeklyCycle.run();
    }

    protected void customer(String user) throws Exception {
        ok("PUT", "/api/v1/me/addresses", user, address(postcode()));
        ok("PUT", "/api/v1/me/dietary-profile", user, wishes(null));
        ok(
                "POST",
                "/api/v1/me/consents/no-allergy-declaration",
                user,
                Map.of("textVersion", ConsentTexts.NO_ALLERGY_DECLARATION_VERSION));
    }

    protected static Map<String, Object> wishes(String diet, UUID... excluded) {
        Map<String, Object> wishes = new HashMap<>(
                Map.of("excludedIngredientIds", List.of(excluded), "cuisines", List.of(), "goals", List.of()));
        wishes.put("diet", diet);
        return wishes;
    }

    /** Lunch and dinner from Monday to Friday for one person: 100 euros. */
    protected Map<String, Object> order() {
        return new HashMap<>(Map.of(
                "planId", planId,
                "categories", List.of("LUNCH", "DINNER"),
                "days", List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"),
                "windows", List.of("MIDDAY"),
                "portions", 1,
                "startWeek", first.toString(),
                "choices", List.of()));
    }

    protected HttpResponse<String> trySubscribe(String user, Map<String, Object> order, int cents, String method)
            throws Exception {
        return call(
                "POST",
                SUBSCRIPTIONS,
                user,
                Map.of(
                        "order", order,
                        "shownTotalCents", cents,
                        "paymentMethod", method,
                        "acceptedTerms", terms(market(), LegalDocument.CUSTOMER_TERMS)));
    }

    protected JsonNode subscribe(String user, String method) throws Exception {
        HttpResponse<String> response = trySubscribe(user, order(), 10_000, method);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return json(response);
    }

    protected JsonNode week(String user, LocalDate monday) throws Exception {
        JsonNode weeks = ok("GET", "/api/v1/me/weeks/" + monday, user, null);
        assertThat(weeks).as("weeks of " + monday).hasSize(1);
        return weeks.get(0);
    }

    protected String subscriptionStatus(String user) throws Exception {
        return ok("GET", SUBSCRIPTIONS, user, null).get(0).get("status").asText();
    }

    protected UUID firstMeal(String user, LocalDate monday, String category) throws Exception {
        for (JsonNode meal : week(user, monday).get("meals")) {
            if (meal.get("category").asText().equals(category)) {
                return uuid(meal, "id");
            }
        }
        throw new AssertionError("no " + category);
    }

    /** Listeners work on another thread. */
    protected void eventually(Callable<Boolean> condition) throws Exception {
        for (int attempt = 0; attempt < 100; attempt++) {
            if (condition.call()) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("It did not happen within five seconds.");
    }
}
