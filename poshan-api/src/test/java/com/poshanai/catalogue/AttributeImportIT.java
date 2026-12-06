package com.poshanai.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ObjectNode;

class AttributeImportIT extends CatalogueIntegrationTest {

    @BeforeEach
    void defineGutHealthOnBreakfast() throws Exception {
        ObjectNode file = sampleFile();
        categories(file)
                .add(jsonMapper.createObjectNode().put("key", "breakfast").put("name", "Breakfast"));
        assertThat(importAsOperator(file).statusCode()).isEqualTo(200);
        String breakfast = jdbcTemplate.queryForObject(
                "SELECT id::text FROM catalogue.category WHERE import_key = 'breakfast'", String.class);
        HttpResponse<String> made = call(
                "POST",
                "/api/v1/operator/attribute-classes",
                "operator",
                "{\"name\":\"Gut health\",\"categoryIds\":[\"" + breakfast + "\"]}");
        String classId = json(made).get(0).get("id").asText();
        call(
                "POST",
                "/api/v1/operator/attribute-classes/" + classId + "/attributes",
                "operator",
                "{\"name\":\"Fibre\",\"kind\":\"SINGLE\",\"labels\":[\"Low\",\"High\"]}");
        call(
                "POST",
                "/api/v1/operator/attribute-classes/" + classId + "/attributes",
                "operator",
                "{\"name\":\"Good for\",\"kind\":\"MULTI\",\"labels\":[\"Fasting\",\"Festival\"]}");
    }

    @Test
    void aFileSetsValuesByNameAndRunningItAgainChangesNothing() throws Exception {
        ObjectNode file = withAttributes(
                "[\"breakfast\"]",
                entry("gut health", "FIBRE", "high"),
                entry("Gut health", "Good for", "Fasting", "Festival"));

        assertThat(importAsOperator(file).statusCode()).isEqualTo(200);
        assertThat(importAsOperator(file).statusCode()).isEqualTo(200);

        assertThat(count("SELECT count(*) FROM catalogue.recipe_attribute_option rao JOIN catalogue.recipe r"
                        + " ON r.id = rao.recipe_id WHERE r.import_key = 'sambar'"))
                .isEqualTo(3);
    }

    @Test
    void aFileThatNamesWhatDoesNotExistOrDoesNotApplyIsRefusedWholly() throws Exception {
        assertRefused(withAttributes("[\"breakfast\"]", entry("Nope", "Fibre", "High")), "no such attribute class");
        assertRefused(withAttributes("[\"breakfast\"]", entry("Gut health", "Nope", "High")), "no such attribute");
        assertRefused(withAttributes("[\"breakfast\"]", entry("Gut health", "Fibre", "Huge")), "no value 'Huge'");
        assertRefused(withAttributes("[\"breakfast\"]", entry("Gut health", "Fibre", "Low", "High")), "only one value");
        assertRefused(withAttributes("[]", entry("Gut health", "Fibre", "High")), "does not apply");
        assertThat(count("SELECT count(*) FROM catalogue.recipe_attribute_option"))
                .isZero();
    }

    private void assertRefused(ObjectNode file, String reason) throws Exception {
        HttpResponse<String> response = importAsOperator(file);
        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(response.body()).contains(reason);
    }

    private ObjectNode withAttributes(String categoriesJson, ObjectNode... entries) throws Exception {
        ObjectNode file = sampleFile();
        categories(file)
                .add(jsonMapper.createObjectNode().put("key", "breakfast").put("name", "Breakfast"));
        array(file, "recipes").forEach(recipe -> {
            ObjectNode node = (ObjectNode) recipe;
            node.set("categories", jsonMapper.readTree(categoriesJson));
            var attributes = node.putArray("attributes");
            for (ObjectNode entry : entries) {
                attributes.add(entry);
            }
        });
        return file;
    }

    private ObjectNode entry(String attributeClass, String attribute, String... values) {
        ObjectNode entry = jsonMapper
                .createObjectNode()
                .put("attributeClass", attributeClass)
                .put("attribute", attribute);
        var list = entry.putArray("values");
        for (String value : values) {
            list.add(value);
        }
        return entry;
    }

    private static tools.jackson.databind.node.ArrayNode categories(ObjectNode file) {
        return file.has("categories")
                ? (tools.jackson.databind.node.ArrayNode) file.get("categories")
                : file.putArray("categories");
    }
}
