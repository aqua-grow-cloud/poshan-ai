package com.poshanai.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.market.LegalDocument;
import com.poshanai.market.LegalTexts;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Shared helpers for tests of the commercial service: people, rights, an area and approved partners in it. */
@TestPropertySource(
        properties = {
            "poshan.commercial.enabled=true",
            "poshan.commercial.address-lookup=fake",
            "poshan.commercial.payment-provider=fake",
            // Tests run the timed jobs themselves.
            "poshan.commercial.job-delay=PT24H"
        })
public abstract class CommercialIntegrationTest extends IntegrationTest {

    protected static final String IBAN = "DE89370400440532013000";
    protected static final byte[] PDF = "%PDF-1.7 test".getBytes(StandardCharsets.UTF_8);

    /** Shorter than the five minutes a token is valid: a whole test run can take longer than that. */
    private static final Duration TOKEN_USE = Duration.ofMinutes(3);

    private record Token(String value, long issuedAt) {
        boolean isFresh() {
            return System.nanoTime() - issuedAt < TOKEN_USE.toNanos();
        }
    }

    private static final Map<String, Token> TOKENS = new ConcurrentHashMap<>();

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected JsonMapper jsonMapper;

    @Autowired
    protected RecordingMailer mailer;

    @Autowired
    protected LegalTexts legalTexts;

    @Autowired
    protected TestClock clock;

    @Autowired
    private ThreadPoolTaskExecutor taskExecutor;

    @BeforeEach
    void startEmpty() throws Exception {
        clock.useRealTime();
        wipe();
        jdbcTemplate.update("UPDATE identity.user_account SET email_verified_at = NULL");
        for (String user : List.of("alice", "bob", "carol", "dave", "operator")) {
            userId(user);
            verifyEmail(user);
        }
        mailer.clear();
    }

    /** Also after each test: the pilot's tests delete ingredients, which nothing may refer to then. */
    private void wipe() {
        jdbcTemplate.execute("TRUNCATE partner.organisation, servicearea.area, servicearea.postcode_interest,"
                + " servicearea.opening_request, settings.parameter_change, customer.delivery_address,"
                + " identity.staff_permission, identity.email_verification, notification.message,"
                + " offering.ingredient_unit, customer.dietary_profile, payment.charge, fulfilment.recall,"
                + " identity.consent_record,"
                + " platform.job_run, platform.event_publication CASCADE");
        String mine = "(SELECT id FROM catalogue.ingredient WHERE import_key LIKE 'commercial-test-%')";
        jdbcTemplate.update("DELETE FROM catalogue.ingredient_allergen WHERE ingredient_id IN " + mine);
        jdbcTemplate.update("DELETE FROM catalogue.ingredient_composition WHERE ingredient_id IN " + mine);
        jdbcTemplate.update("DELETE FROM catalogue.ingredient WHERE import_key LIKE 'commercial-test-%'");
    }

    /** Mails are written in the background; emptying the tables under them ends in a deadlock. */
    private void waitForBackgroundWork() throws InterruptedException {
        for (int i = 0; i < 100 && (taskExecutor.getActiveCount() > 0 || taskExecutor.getQueueSize() > 0); i++) {
            Thread.sleep(50);
        }
    }

    @AfterEach
    void leaveNothingBehind() throws InterruptedException {
        waitForBackgroundWork();
        clock.useRealTime();
        wipe();
    }

    /** The version of a legal text that has to be accepted in this country. */
    protected String terms(String market, LegalDocument document) {
        return legalTexts.current(market, document).version();
    }

    protected List<String> acceptedBy(String user, String type) throws Exception {
        return jdbcTemplate.queryForList(
                "SELECT text_version FROM identity.consent_record WHERE user_id = ? AND type = ? ORDER BY granted_at",
                String.class,
                userId(user),
                type);
    }

    protected HttpResponse<String> call(String method, String path, String user, Object body) throws Exception {
        String json = body == null || body instanceof String ? (String) body : jsonMapper.writeValueAsString(body);
        return sendWithBearer(method, path, token(user), json);
    }

    /** The answer as JSON after checking that the call worked. */
    protected JsonNode ok(String method, String path, String user, Object body) throws Exception {
        HttpResponse<String> response = call(method, path, user, body);
        assertThat(response.statusCode())
                .as(method + " " + path + ": " + response.body())
                .isBetween(200, 299);
        return response.body().isBlank() ? jsonMapper.nullNode() : jsonMapper.readTree(response.body());
    }

    protected int status(String method, String path, String user, Object body) throws Exception {
        return call(method, path, user, body).statusCode();
    }

    protected JsonNode json(HttpResponse<String> response) {
        return jsonMapper.readTree(response.body());
    }

    protected String token(String user) {
        return TOKENS.compute(user, (name, known) -> {
                    if (known != null && known.isFresh()) {
                        return known;
                    }
                    try {
                        return new Token(accessToken(REALM, name, name + "-test-only"), System.nanoTime());
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                })
                .value();
    }

    protected static String email(String user) {
        return user + "@poshan.test";
    }

    protected UUID userId(String user) throws Exception {
        return uuid(ok("GET", "/api/v1/me", user, null), "userId");
    }

    protected static UUID uuid(JsonNode node, String field) {
        return UUID.fromString(node.get(field).asText());
    }

    protected int count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Integer.class, args);
    }

    protected int audited(String action, UUID targetId) {
        return count("SELECT count(*) FROM audit.audit_event WHERE action = ? AND target_id = ?", action, targetId);
    }

    protected void verifyEmail(String user) {
        jdbcTemplate.update("UPDATE identity.user_account SET email_verified_at = now() WHERE email = ?", email(user));
    }

    protected void permit(String user, String... permissions) throws Exception {
        for (String permission : permissions) {
            ok(
                    "POST",
                    "/api/v1/operator/permissions",
                    "operator",
                    Map.of("email", email(user), "permission", permission));
        }
    }

    /** Where the partners and areas of a test are, unless it says otherwise. */
    protected String market() {
        return "DE";
    }

    protected UUID area(String name, String... postcodes) throws Exception {
        return areaIn(market(), name, postcodes);
    }

    protected UUID areaIn(String market, String name, String... postcodes) throws Exception {
        permit("operator", "CONFIGURATION");
        return uuid(
                ok(
                        "POST",
                        "/api/v1/operator/areas",
                        "operator",
                        Map.of("name", name, "market", market, "postcodes", postcodes)),
                "id");
    }

    /** Opens an area without its partners, for tests that are not about opening. */
    protected void openAnyway(UUID areaId) {
        jdbcTemplate.update("UPDATE servicearea.area SET status = 'OPEN' WHERE id = ?", areaId);
    }

    protected UUID organisation(String owner, String type, String name) throws Exception {
        return organisationIn(market(), owner, type, name);
    }

    protected UUID organisationIn(String market, String owner, String type, String name) throws Exception {
        return uuid(
                ok("POST", "/api/v1/organisations", owner, Map.of("market", market, "type", type, "name", name)), "id");
    }

    protected UUID kitchen(String owner, UUID organisationId, String name, String postcode) throws Exception {
        String market = jdbcTemplate.queryForObject(
                "SELECT market FROM partner.organisation WHERE id = ?", String.class, organisationId);
        Map<String, Object> kitchen = place(market, postcode);
        if (market.equals("DE")) {
            kitchen.putAll(Map.of("street", "Herdweg", "houseNumber", "1")); // Not where the customers live.
        }
        kitchen.putAll(Map.of("name", name, "phone", "+49 711 1234567", "allergens", List.of("MILK")));
        return uuid(ok("POST", "/api/v1/organisations/" + organisationId + "/kitchens", owner, kitchen), "id");
    }

    /** A place as it is written in that country. */
    protected static Map<String, Object> place(String market, String postcode) {
        return new HashMap<>(
                market.equals("IN")
                        ? Map.of(
                                "houseNumber", "Flat 4B, Lotus Residency",
                                "street", "Road 12, Banjara Hills",
                                "postcode", postcode,
                                "city", "Hyderabad",
                                "region", "Telangana")
                        : Map.of(
                                "street", "Königstraße",
                                "houseNumber", "10a",
                                "postcode", postcode,
                                "city", "Stuttgart"));
    }

    protected UUID verificationOf(String owner, UUID organisationId, UUID kitchenId) throws Exception {
        for (JsonNode verification :
                ok("GET", "/api/v1/organisations/" + organisationId + "/verifications", owner, null)) {
            if (kitchenId == null
                    || kitchenId.toString().equals(verification.get("kitchenId").asText())) {
                return uuid(verification, "id");
            }
        }
        throw new AssertionError("no verification");
    }

    protected static Map<String, Object> details() {
        Map<String, Object> details = new HashMap<>(Map.of(
                "legalName", "Partner GmbH",
                "taxNumber", "99/123/45678",
                "iban", IBAN,
                "publicTitle", "Dietitian",
                "qualification", "State-certified dietitian",
                "issuer", "Regierungspräsidium Stuttgart",
                "vehicle", "BICYCLE",
                "insulatedTransport", true));
        return details;
    }

    protected static Map<String, Object> indianDetails() {
        Map<String, Object> details = details();
        details.remove("iban");
        details.put("accountNumber", "001234567890");
        details.put("bankCode", "SBIN0001234");
        details.put("foodLicence", "10012345000123");
        details.put("taxNumber", "AAPFU0939F");
        details.put("salesTaxNumber", "36AAPFU0939F1ZV");
        return details;
    }

    protected static List<String> mandatoryDocuments(String type) {
        return switch (type) {
            case "NUTRITIONIST" -> List.of("QUALIFICATION");
            case "KITCHEN" -> List.of("FOOD_BUSINESS_REGISTRATION", "HYGIENE_PLAN", "INSURANCE", "STAFF_INSTRUCTION");
            default -> List.of("IDENTITY", "INSURANCE", "COOLING_EQUIPMENT");
        };
    }

    protected HttpResponse<String> upload(
            String user, UUID verificationId, String type, String contentType, byte[] file) throws Exception {
        return uploadTo(
                user,
                "/api/v1/verifications/" + verificationId + "/documents?type=" + type + "&issuedOn=2026-01-01",
                contentType,
                file);
    }

    protected HttpResponse<String> uploadTo(String user, String path, String contentType, byte[] file)
            throws Exception {
        String boundary = "test-boundary";
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"proof.pdf\"\r\n"
                        + "Content-Type: " + contentType + "\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write(file);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return http.send(
                HttpRequest.newBuilder(api(path))
                        .header("Authorization", "Bearer " + token(user))
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    protected void submitComplete(String owner, UUID verificationId, String type) throws Exception {
        String market = jdbcTemplate.queryForObject(
                "SELECT o.market FROM partner.organisation o JOIN partner.verification v ON v.organisation_id = o.id"
                        + " WHERE v.id = ?",
                String.class,
                verificationId);
        ok(
                "PUT",
                "/api/v1/verifications/" + verificationId + "/details",
                owner,
                market.equals("IN") ? indianDetails() : details());
        for (String document : mandatoryDocuments(type)) {
            assertThat(upload(owner, verificationId, document, "application/pdf", PDF)
                            .statusCode())
                    .isEqualTo(201);
        }
        ok(
                "POST",
                "/api/v1/verifications/" + verificationId + "/submit",
                owner,
                Map.of("termsVersion", terms(market, LegalDocument.PARTNER_TERMS)));
    }

    protected void passAllDocuments(String reviewer, UUID verificationId, LocalDate validUntil) throws Exception {
        for (UUID document : jdbcTemplate.queryForList(
                "SELECT id FROM partner.document WHERE verification_id = ?", UUID.class, verificationId)) {
            ok(
                    "POST",
                    "/api/v1/operator/verifications/" + verificationId + "/documents/" + document + "/check",
                    reviewer,
                    Map.of("result", "PASSED", "validUntil", validUntil.toString()));
        }
    }

    protected HttpResponse<String> decide(String reviewer, UUID verificationId, String decision) throws Exception {
        return call(
                "POST",
                "/api/v1/operator/verifications/" + verificationId + "/decision",
                reviewer,
                Map.of("decision", decision, "reason", "Checked by a test"));
    }

    /** The whole way of a partner from application to approval. The reviewer must not work for the partner. */
    protected void approve(String owner, UUID organisationId, UUID kitchenId, String type) throws Exception {
        permit("operator", "OPERATIONS");
        UUID verification = verificationOf(owner, organisationId, kitchenId);
        submitComplete(owner, verification, type);
        passAllDocuments("operator", verification, LocalDate.now(clock).plusYears(2));
        assertThat(decide("operator", verification, "APPROVED").statusCode()).isEqualTo(200);
    }

    protected UUID approvedOrganisation(String owner, String type, String name) throws Exception {
        UUID organisation = organisation(owner, type, name);
        approve(owner, organisation, null, type);
        return organisation;
    }

    protected UUID approvedKitchen(String owner, UUID organisationId, String name, String postcode) throws Exception {
        UUID kitchen = kitchen(owner, organisationId, name, postcode);
        approve(owner, organisationId, kitchen, "KITCHEN");
        return kitchen;
    }

    /** Makes a delivery partner available in every window of every weekday. */
    protected void availableAlways(String owner, UUID organisationId, UUID areaId) throws Exception {
        List<Map<String, Object>> slots = new ArrayList<>();
        for (String window : List.of("EVENING_BEFORE", "MORNING", "MIDDAY")) {
            for (DayOfWeek day : DayOfWeek.values()) {
                slots.add(Map.of("areaId", areaId, "window", window, "weekday", day.name()));
            }
        }
        ok("PUT", "/api/v1/organisations/" + organisationId + "/availability", owner, Map.of("slots", slots));
    }

    protected Map<String, Object> address(String postcode) {
        return addressIn(market(), postcode);
    }

    protected static Map<String, Object> addressIn(String market, String postcode) {
        Map<String, Object> address = place(market, postcode);
        address.putAll(Map.of(
                "market", market,
                "recipientName", "Test Person",
                "phone", "+49 171 1234567",
                "instructions", "Second floor",
                "unattendedAllowed", false));
        return address;
    }

    /** A published ingredient with 10 g protein, 10 g carbohydrate and 2 g fat per 100 g, so 98 kcal. */
    protected UUID ingredient(String name, String dietClass, String... allergens) {
        return ingredient(name, dietClass, "PUBLISHED", new BigDecimal("10"), allergens);
    }

    /** @param proteinG null for a value the source does not have */
    protected UUID ingredient(String name, String dietClass, String status, BigDecimal proteinG, String... allergens) {
        UUID source = jdbcTemplate.queryForObject(
                "INSERT INTO catalogue.composition_source (id, name, version, created_at)"
                        + " VALUES (gen_random_uuid(), 'COMMERCIAL-TEST', '1', now())"
                        + " ON CONFLICT (name, version) DO UPDATE SET version = '1' RETURNING id",
                UUID.class);
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO catalogue.ingredient (id, import_key, name, purchase_channel, grocery_category,"
                        + " diet_class, status, created_at, updated_at)"
                        + " VALUES (?, ?, ?, 'SUPERMARKET', 'test', ?, ?, '2026-01-01', '2026-01-01')",
                id,
                "commercial-test-" + id,
                name,
                dietClass,
                status);
        jdbcTemplate.update(
                "INSERT INTO catalogue.ingredient_composition (id, ingredient_id, source_id, source_record_ref, kcal,"
                        + " protein_g, carbs_g, fat_g, fibre_g, updated_at)"
                        + " VALUES (gen_random_uuid(), ?, ?, 'T', 100, ?, 10, 2, 3, '2026-01-01')",
                id,
                source,
                proteinG);
        for (String allergen : allergens) {
            jdbcTemplate.update("INSERT INTO catalogue.ingredient_allergen VALUES (?, ?)", id, allergen);
        }
        return id;
    }

    protected static Map<String, Object> line(UUID ingredientId, int quantity, String unit) {
        return new HashMap<>(
                Map.of("ingredientId", ingredientId, "quantity", quantity, "unit", unit, "lossPercent", 0));
    }

    /** A recipe for two servings of 300 g that has everything needed for selling it. */
    protected Map<String, Object> recipeBody(String name, String category, UUID... ingredientIds) {
        List<Map<String, Object>> lines = new ArrayList<>();
        for (UUID ingredient : ingredientIds) {
            lines.add(line(ingredient, 600 / ingredientIds.length, "GRAM"));
        }
        Map<String, Object> source = new HashMap<>(Map.of(
                "type", "ORIGINAL_WORK",
                "author", "Alice",
                "licenceUnlimited", false,
                "commercialRights", true,
                "declared", true));
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("description", "A plain dish.");
        body.put("category", category);
        body.put("cuisine", "South Indian");
        body.put("prepMinutes", 10);
        body.put("cookMinutes", 20);
        body.put("servings", 2);
        body.put("servingSizeG", 300);
        body.put("forSale", true);
        body.put("lines", lines);
        body.put("steps", List.of("Cook it."));
        body.put("extraAllergens", List.of());
        body.put("storage", "Refrigerated");
        body.put("maxStorageCelsius", 5);
        body.put("minCoreCelsius", 75);
        body.put("shelfLifeDays", 3);
        body.put("reheating", "Five minutes at 180 degrees");
        body.put("shared", false);
        body.put("source", source);
        return body;
    }

    protected JsonNode recipe(String author, UUID organisationId, Map<String, Object> body) throws Exception {
        return ok("POST", "/api/v1/organisations/" + organisationId + "/recipes", author, body);
    }

    protected static Map<String, Object> passed() {
        return Map.of("rights", true, "allergens", true, "nutrition", true, "foodSafety", true, "claims", true);
    }

    /** Submits, reviews (as dave) and publishes. */
    protected void release(String author, String kind, UUID id, LocalDate firstWeek) throws Exception {
        permit("dave", "CONTENT_REVIEW");
        ok("POST", "/api/v1/content/" + kind + "/" + id + "/submission", author, null);
        ok(
                "POST",
                "/api/v1/operator/content/" + kind + "/" + id + "/review",
                "dave",
                Map.of("checklist", passed(), "approve", true));
        ok(
                "POST",
                "/api/v1/content/" + kind + "/" + id + "/publication",
                author,
                firstWeek == null ? Map.of() : Map.of("firstWeek", firstWeek.toString()));
    }

    /** @return the published recipe version */
    protected JsonNode publishedRecipe(String author, UUID organisationId, Map<String, Object> body) throws Exception {
        JsonNode version = recipe(author, organisationId, body);
        release(author, "RECIPE", uuid(version, "id"), null);
        return version;
    }

    protected static Map<String, Object> mealBody(String category, int priceCents, UUID... kitchens) {
        return new HashMap<>(Map.of(
                "category",
                category,
                "portionG",
                300,
                "packaging",
                "Reusable bowl",
                "useByDays",
                2,
                "priceCents",
                priceCents,
                "taxPercent",
                7,
                "kitchenIds",
                List.of(kitchens)));
    }

    /** An active meal from a freshly published recipe. */
    protected UUID meal(
            String author, UUID organisationId, String name, String category, int priceCents, UUID kitchen, UUID... of)
            throws Exception {
        JsonNode version = publishedRecipe(author, organisationId, recipeBody(name, category, of));
        permit("operator", "OPERATIONS");
        Map<String, Object> body = mealBody(category, priceCents, kitchen);
        body.put("taxPercent", marketOf(kitchen).equals("IN") ? 5 : 7);
        UUID meal = uuid(
                ok(
                        "POST",
                        "/api/v1/operator/meals",
                        "operator",
                        Map.of("recipeId", uuid(version, "recipeId"), "market", marketOf(kitchen), "meal", body)),
                "mealId");
        ok("POST", "/api/v1/operator/meals/" + meal + "/activation", "operator", Map.of("active", true));
        return meal;
    }

    private String marketOf(UUID kitchen) {
        return jdbcTemplate.queryForObject(
                "SELECT o.market FROM partner.organisation o JOIN partner.kitchen k ON k.organisation_id = o.id"
                        + " WHERE k.id = ?",
                String.class,
                kitchen);
    }

    /** The same meal of each category on every day of a one-week plan. */
    protected static Map<String, Object> planBody(String name, Map<String, UUID> mealByCategory) {
        List<Map<String, Object>> slots = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            mealByCategory.forEach((category, meal) -> slots.add(
                    Map.of("week", 1, "weekday", day.name(), "category", category, "option", 0, "mealId", meal)));
        }
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("goal", "More protein");
        body.put("description", "A week of plain dishes.");
        body.put("weeks", 1);
        body.put("categories", List.copyOf(mealByCategory.keySet()));
        body.put("slots", slots);
        return body;
    }

    protected JsonNode plan(String author, UUID organisationId, Map<String, Object> body) throws Exception {
        return ok("POST", "/api/v1/organisations/" + organisationId + "/plans", author, body);
    }

    protected LocalDate monday(int weeksAhead) {
        return LocalDate.now(clock)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .plusWeeks(weeksAhead);
    }
}
