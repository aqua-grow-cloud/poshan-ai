package com.poshanai.offering;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class RecipeContentIT extends CommercialIntegrationTest {

    private UUID nutritionist;
    private UUID lentils;

    @BeforeEach
    void nutritionist() throws Exception {
        nutritionist = approvedOrganisation("alice", "NUTRITIONIST", "Alice Nutrition");
        lentils = ingredient("Test lentils", "VEGAN");
    }

    private static String version(UUID id) {
        return "/api/v1/recipe-versions/" + id;
    }

    private static String content(UUID id, String action) {
        return "/api/v1/content/RECIPE/" + id + "/" + action;
    }

    private static String review(UUID id) {
        return "/api/v1/operator/content/RECIPE/" + id + "/review";
    }

    @Test
    void nutritionAllergensAndDietFollowFromTheIngredients() throws Exception {
        UUID ghee = ingredient("Test ghee", "VEGETARIAN", "MILK");
        JsonNode recipe = recipe("alice", nutritionist, recipeBody("Dal", "LUNCH", lentils, ghee));

        // 600 g at 98 kcal per 100 g (4 per g protein and carbohydrate, 9 per g fat), shared by two servings.
        assertThat(recipe.at("/nutritionPerServing/kcal").asDouble()).isEqualTo(294.0);
        assertThat(recipe.get("allergens").toString()).isEqualTo("[\"MILK\"]");
        assertThat(recipe.get("diets").toString()).isEqualTo("[\"VEGETARIAN\"]");
        assertThat(recipe.get("nutritionSources").toString()).contains("COMMERCIAL-TEST");
        assertThat(recipe.get("problems")).isEmpty();
    }

    @Test
    void aMissingValueIsShownAsMissingAndNeverAsZero() throws Exception {
        UUID unknown = ingredient("Test unknown protein", "VEGAN", "PUBLISHED", (BigDecimal) null);
        JsonNode recipe = recipe("alice", nutritionist, recipeBody("Soup", "LUNCH", lentils, unknown));

        assertThat(recipe.at("/nutritionPerServing/proteinG").isNull()).isTrue();
        assertThat(recipe.get("missingNutrients").toString()).contains("PROTEIN");
    }

    @Test
    void preparationLossIsNotEatenAndHouseholdMeasuresNeedAWeight() throws Exception {
        Map<String, Object> body = recipeBody("Peeled", "LUNCH", lentils);
        Map<String, Object> line = line(lentils, 4, "CUP");
        line.put("lossPercent", 50);
        body.put("lines", List.of(line));
        JsonNode recipe = recipe("alice", nutritionist, body);
        assertThat(recipe.get("problems").toString()).contains("what this weighs");
        UUID id = uuid(recipe, "id");
        assertThat(status("POST", content(id, "submission"), "alice", null)).isEqualTo(409);

        permit("dave", "CONTENT_REVIEW");
        String weights = "/api/v1/operator/ingredients/" + lentils + "/weights";
        assertThat(status("PUT", weights, "alice", Map.of("unit", "CUP", "grams", 200)))
                .isEqualTo(403);
        ok("PUT", weights, "dave", Map.of("unit", "CUP", "grams", 200));

        // 4 cups of 200 g, half of it lost, for two servings.
        assertThat(ok("GET", version(id), "alice", null)
                        .at("/nutritionPerServing/kcal")
                        .asDouble())
                .isEqualTo(196.0);
    }

    @Test
    void anUnreviewedIngredientBlocksSubmission() throws Exception {
        UUID draft = ingredient("Test draft", "VEGAN", "DRAFT", BigDecimal.TEN);
        UUID id = uuid(recipe("alice", nutritionist, recipeBody("Soup", "LUNCH", draft)), "id");
        HttpResponse<String> response = call("POST", content(id, "submission"), "alice", null);
        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("allergens");
    }

    @Test
    void sellingNeedsRightsAndALicenceNeedsItsFile() throws Exception {
        Map<String, Object> body = recipeBody("Licensed", "LUNCH", lentils);
        Map<String, Object> source = new HashMap<>(Map.of(
                "type",
                "LICENSED",
                "author",
                "Somebody",
                "licenceUntil",
                LocalDate.now(clock).plusDays(20).toString(),
                "licenceUnlimited",
                false,
                "commercialRights",
                false,
                "declared",
                true));
        body.put("source", source);
        UUID noRights = uuid(recipe("alice", nutritionist, body), "id");
        assertThat(call("POST", content(noRights, "submission"), "alice", null).body())
                .contains("prepare it commercially");

        source.put("commercialRights", true);
        UUID id = uuid(recipe("alice", nutritionist, body), "id");
        assertThat(call("POST", content(id, "submission"), "alice", null).body())
                .contains("written permission");

        assertThat(uploadTo("alice", version(id) + "/licence", "application/pdf", "<html>".getBytes())
                        .statusCode())
                .isEqualTo(400);
        assertThat(uploadTo("bob", version(id) + "/licence", "application/pdf", PDF)
                        .statusCode())
                .isEqualTo(404);
        assertThat(uploadTo("alice", version(id) + "/licence", "application/pdf", PDF)
                        .statusCode())
                .isEqualTo(200);
        release("alice", "RECIPE", id, null);

        // After the licence has ended the recipe cannot become a meal any more.
        clock.set(clock.instant().plus(Duration.ofDays(30)));
        permit("operator", "OPERATIONS");
        UUID recipeId = uuid(ok("GET", version(id), "alice", null), "recipeId");
        HttpResponse<String> meal = call(
                "POST",
                "/api/v1/operator/meals",
                "operator",
                Map.of("recipeId", recipeId, "market", "DE", "meal", mealBody("LUNCH", 900)));
        assertThat(meal.statusCode()).isEqualTo(409);
        assertThat(meal.body()).contains("still valid");
    }

    @Test
    void aReferenceToPublicWorkCanNeverBeSold() throws Exception {
        String references = "/api/v1/organisations/" + nutritionist + "/references";
        Map<String, Object> body = new HashMap<>(Map.of(
                "title", "Dal video",
                "creator", "A public channel",
                "link", "javascript:alert(1)",
                "description", "How somebody else does it"));
        assertThat(status("POST", references, "alice", body)).isEqualTo(400);
        body.put("link", "https://video.example/watch");
        JsonNode reference = ok("POST", references, "alice", body);
        assertThat(reference.get("educationalOnly").asBoolean()).isTrue();
        UUID id = uuid(reference, "id");
        release("alice", "REFERENCE", id, null);
        assertThat(get("/api/v1/menu/references").body()).contains("Dal video");

        permit("operator", "OPERATIONS");
        HttpResponse<String> meal = call(
                "POST",
                "/api/v1/operator/meals",
                "operator",
                Map.of("recipeId", id, "market", "DE", "meal", mealBody("LUNCH", 900)));
        assertThat(meal.statusCode()).isEqualTo(409);
        assertThat(meal.body()).contains("never be sold");
        assertThat(status("GET", version(id), "alice", null)).isEqualTo(404);
    }

    @Test
    void somebodyElseReviewsAndEveryCheckHasToPass() throws Exception {
        UUID id = uuid(recipe("alice", nutritionist, recipeBody("Dal", "LUNCH", lentils)), "id");
        assertThat(status("POST", content(id, "publication"), "alice", Map.of()))
                .isEqualTo(409);
        ok("POST", content(id, "submission"), "alice", null);
        Map<String, Object> approval = Map.of("checklist", passed(), "approve", true);

        assertThat(status("POST", review(id), "bob", approval)).isEqualTo(403);
        permit("alice", "CONTENT_REVIEW");
        assertThat(status("POST", review(id), "alice", approval)).isEqualTo(403);

        permit("dave", "CONTENT_REVIEW");
        assertThat(ok("GET", "/api/v1/operator/content/queue", "dave", null)
                        .get(0)
                        .get("title")
                        .asText())
                .isEqualTo("Dal");
        Map<String, Object> failed = new HashMap<>(passed());
        failed.put("foodSafety", false);
        assertThat(status("POST", review(id), "dave", Map.of("checklist", failed, "approve", true)))
                .isEqualTo(409);
        assertThat(status("POST", review(id), "dave", Map.of("checklist", failed, "approve", false)))
                .isEqualTo(400);
        ok("POST", review(id), "dave", Map.of("checklist", failed, "approve", false, "reason", "Say how to cool it"));

        JsonNode returned = ok("GET", version(id), "alice", null);
        assertThat(returned.get("status").asText()).isEqualTo("CHANGES_REQUESTED");
        assertThat(returned.get("reason").asText()).isEqualTo("Say how to cool it");
        mailer.await(email("alice"), "needs changes");
        assertThat(audited("CONTENT_STATUS_CHANGED", id)).isEqualTo(2);
    }

    @Test
    void aReviewerReadsEverythingWithNames() throws Exception {
        UUID id = uuid(recipe("alice", nutritionist, recipeBody("Dal", "LUNCH", lentils)), "id");
        assertThat(uploadTo("alice", version(id) + "/licence", "application/pdf", PDF)
                        .statusCode())
                .isEqualTo(200);
        String sheet = "/api/v1/operator/content/RECIPE/" + id;
        permit("dave", "CONTENT_REVIEW");
        // A draft is nobody's business but the author's.
        assertThat(status("GET", sheet, "dave", null)).isEqualTo(404);
        ok("POST", content(id, "submission"), "alice", null);

        JsonNode view = ok("GET", sheet, "dave", null);
        assertThat(view.get("title").asString()).isEqualTo("Dal");
        assertThat(view.at("/recipe/content/name").asString()).isEqualTo("Dal");
        assertThat(view.get("names").get(lentils.toString()).asString()).isEqualTo("Test lentils");
        assertThat(view.get("plan").isNull()).isTrue();
        HttpResponse<String> licence = call("GET", "/api/v1/operator/recipe-versions/" + id + "/licence", "dave", null);
        assertThat(licence.statusCode()).isEqualTo(200);
        assertThat(licence.headers().firstValue("Content-Disposition").orElseThrow())
                .startsWith("attachment");

        for (String path : List.of(sheet, "/api/v1/operator/recipe-versions/" + id + "/licence")) {
            assertThat(status("GET", path, "alice", null)).isEqualTo(403);
        }
        assertThat(status("GET", "/api/v1/operator/content/PLAN/" + id, "dave", null))
                .isEqualTo(404);
    }

    @Test
    void aReviewerOpensAReference() throws Exception {
        UUID id = uuid(
                ok(
                        "POST",
                        "/api/v1/organisations/" + nutritionist + "/references",
                        "alice",
                        Map.of(
                                "title", "Dal video",
                                "creator", "A public channel",
                                "link", "https://video.example/watch",
                                "description", "How somebody else does it")),
                "id");
        ok("POST", "/api/v1/content/REFERENCE/" + id + "/submission", "alice", null);
        permit("dave", "CONTENT_REVIEW");
        assertThat(ok("GET", "/api/v1/operator/content/REFERENCE/" + id, "dave", null)
                        .at("/reference/link")
                        .asString())
                .isEqualTo("https://video.example/watch");
    }

    @Test
    void healthClaimsStopTheApproval() throws Exception {
        Map<String, Object> body = recipeBody("Detox soup", "LUNCH", lentils);
        UUID id = uuid(recipe("alice", nutritionist, body), "id");
        ok("POST", content(id, "submission"), "alice", null);
        permit("dave", "CONTENT_REVIEW");
        HttpResponse<String> response =
                call("POST", review(id), "dave", Map.of("checklist", passed(), "approve", true));
        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("Detox");
    }

    @Test
    void aPublishedVersionStaysAsItIsAndANewOneReplacesIt() throws Exception {
        JsonNode first = publishedRecipe("alice", nutritionist, recipeBody("Dal", "LUNCH", lentils));
        UUID firstId = uuid(first, "id");
        Map<String, Object> changed = recipeBody("Better dal", "LUNCH", lentils);
        assertThat(status("PUT", version(firstId), "alice", Map.of("editVersion", 99, "content", changed)))
                .isEqualTo(409);

        JsonNode second = ok("POST", version(firstId) + "/next", "alice", null);
        UUID secondId = uuid(second, "id");
        assertThat(second.get("versionNo").asInt()).isEqualTo(2);
        assertThat(status("POST", version(firstId) + "/next", "alice", null)).isEqualTo(409);

        long editVersion = second.get("editVersion").asLong();
        ok("PUT", version(secondId), "alice", Map.of("editVersion", editVersion, "content", changed));
        // A second window that still shows the old text must not overwrite the change.
        assertThat(status("PUT", version(secondId), "alice", Map.of("editVersion", editVersion, "content", changed)))
                .isEqualTo(409);
        release("alice", "RECIPE", secondId, null);

        JsonNode old = ok("GET", version(firstId), "alice", null);
        assertThat(old.get("status").asText()).isEqualTo("SUPERSEDED");
        assertThat(old.at("/content/name").asText()).isEqualTo("Dal");
        assertThat(ok("GET", version(secondId), "alice", null).get("status").asText())
                .isEqualTo("PUBLISHED");
    }

    @Test
    void anUncheckedNutritionistCanDraftButNotSubmit() throws Exception {
        UUID unchecked = organisation("carol", "NUTRITIONIST", "Carol Nutrition");
        UUID id = uuid(recipe("carol", unchecked, recipeBody("Dal", "LUNCH", lentils)), "id");
        assertThat(status("POST", content(id, "submission"), "carol", null)).isEqualTo(409);
    }

    @Test
    void otherNutritionistsCannotSeeOrChangeIt() throws Exception {
        approvedOrganisation("bob", "NUTRITIONIST", "Bob Nutrition");
        UUID id = uuid(recipe("alice", nutritionist, recipeBody("Secret", "LUNCH", lentils)), "id");
        Map<String, Object> edit = Map.of("editVersion", 0, "content", recipeBody("Stolen", "LUNCH", lentils));

        assertThat(status("GET", version(id), "bob", null)).isEqualTo(404);
        assertThat(status("PUT", version(id), "bob", edit)).isEqualTo(404);
        assertThat(status("POST", version(id) + "/next", "bob", null)).isEqualTo(404);
        assertThat(status("POST", content(id, "submission"), "bob", null)).isEqualTo(404);
        assertThat(status("POST", content(id, "withdrawal"), "bob", Map.of("reason", "x")))
                .isEqualTo(404);
        assertThat(status("GET", "/api/v1/organisations/" + nutritionist + "/recipes", "bob", null))
                .isEqualTo(404);
        assertThat(sendWithBearer("GET", version(id), null, null).statusCode()).isEqualTo(401);

        // A reviewer does not see drafts either, only what was submitted.
        permit("dave", "CONTENT_REVIEW");
        assertThat(status("GET", version(id), "dave", null)).isEqualTo(404);
        ok("POST", content(id, "submission"), "alice", null);
        assertThat(status("GET", version(id), "dave", null)).isEqualTo(200);
    }

    @Test
    void aSafetyBlockNeedsItsOwnRightAndCoversEveryVersion() throws Exception {
        JsonNode recipe = publishedRecipe("alice", nutritionist, recipeBody("Dal", "LUNCH", lentils));
        UUID id = uuid(recipe, "id");
        UUID next = uuid(ok("POST", version(id) + "/next", "alice", null), "id");
        release("alice", "RECIPE", next, null);

        String block = "/api/v1/operator/recipe-versions/" + next + "/safety-block";
        assertThat(status("POST", block, "dave", Map.of("reason", "Glass"))).isEqualTo(403);
        permit("dave", "RECALL");
        ok("POST", block, "dave", Map.of("reason", "Glass"));
        for (UUID blocked : List.of(id, next)) {
            assertThat(ok("GET", version(blocked), "alice", null).get("status").asText())
                    .isEqualTo("WITHDRAWN");
        }
        assertThat(audited("CONTENT_WITHDRAWN", next)).isEqualTo(1);
    }

    @Test
    void aMissingIngredientCanBeAskedFor() throws Exception {
        String requests = "/api/v1/organisations/" + nutritionist + "/ingredient-requests";
        UUID id = uuid(ok("POST", requests, "alice", Map.of("name", "Moringa")), "id");
        assertThat(status("GET", requests, "bob", null)).isEqualTo(404);
        permit("dave", "CONTENT_REVIEW");
        String answer = "/api/v1/operator/ingredient-requests/" + id + "/answer";
        assertThat(status("POST", answer, "alice", Map.of("answer", "yes"))).isEqualTo(403);
        ok("POST", answer, "dave", Map.of("ingredientId", lentils, "answer", "Use this one"));
        assertThat(status("POST", answer, "dave", Map.of("answer", "again"))).isEqualTo(409);
        assertThat(ok("GET", requests, "alice", null).get(0).get("status").asText())
                .isEqualTo("ADDED");
    }
}
