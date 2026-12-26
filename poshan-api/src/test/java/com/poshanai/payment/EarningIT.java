package com.poshanai.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.DeliveryIntegrationTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** What partners get, and that nobody pays themselves. */
class EarningIT extends DeliveryIntegrationTest {

    @Autowired
    private StatementService statementService;

    private String kitchenOrg() {
        return "/api/v1/organisations/" + kitchenOrganisation;
    }

    private JsonNode statementOf(String owner, UUID organisation) throws Exception {
        return ok("GET", "/api/v1/organisations/" + organisation + "/statements", owner, null);
    }

    private String month() {
        return first.toString().substring(0, 7);
    }

    private void deliveredAndMonthOver() throws Exception {
        payRate(nutritionist, "PORTION_CONTENT", 50);
        // Accepted at 4.00; a later rate does not touch this work.
        payRate(kitchenOrganisation, "PORTION_COOKED", 999);
        payRate(courier, "BOX_DELIVERED", 350);
        String url = runOnTheWay();
        clock.set(at(first, "11:10"));
        assertThat(hand(url, myRun("dave", courier, 0).at("/stops/0"), codeOf("carol"))
                        .statusCode())
                .isEqualTo(200);
        clock.set(at(first.plusMonths(1).withDayOfMonth(1), "06:00"));
        statementService.closeLastMonth();
        statementService.closeLastMonth();
    }

    @Test
    void everyPartnerGetsOneStatementWithTheAgreedRates() throws Exception {
        deliveredAndMonthOver();
        JsonNode kitchenStatement = statementOf("bob", kitchenOrganisation);
        assertThat(kitchenStatement).hasSize(1);
        assertThat(kitchenStatement.at("/0/totalCents").asInt()).isEqualTo(800);
        assertThat(kitchenStatement.at("/0/lines")).hasSize(2);
        assertThat(kitchenStatement.at("/0/lines/0/unitCents").asInt()).isEqualTo(400);
        assertThat(statementOf("dave", courier).at("/0/totalCents").asInt()).isEqualTo(350);
        assertThat(statementOf("alice", nutritionist).at("/0/totalCents").asInt())
                .isEqualTo(100);
        mailer.await(email("dave"), "Your statement");
        assertThat(status("GET", kitchenOrg() + "/statements", "dave", null)).isEqualTo(404);
        assertThat(status("GET", kitchenOrg() + "/earnings?month=" + month(), "dave", null))
                .isEqualTo(404);
        assertThat(status("GET", "/api/v1/operator/statements", "dave", null)).isEqualTo(403);
    }

    @Test
    void aDisputedLineWaitsAndTheRestIsPaid() throws Exception {
        deliveredAndMonthOver();
        JsonNode line = ok("GET", kitchenOrg() + "/earnings?month=" + month(), "bob", null)
                .get(0);
        String dispute = "/earnings/" + uuid(line, "id") + "/dispute";
        assertThat(status("POST", courierUrl + dispute, "dave", Map.of("note", "Mine")))
                .isEqualTo(404);
        ok("POST", kitchenOrg() + dispute, "bob", Map.of("note", "It was two portions"));
        JsonNode statement = statementOf("bob", kitchenOrganisation).get(0);
        assertThat(statement.get("totalCents").asInt()).isEqualTo(400);
        String url = "/api/v1/operator/statements/" + uuid(statement, "id");
        Map<String, Object> transfer = Map.of("paidOn", "2027-01-05", "bankReference", "TX-1");
        assertThat(status("POST", url + "/payment", "operator", transfer)).isEqualTo(409);
        assertThat(status("POST", url + "/approval", "bob", null)).isEqualTo(403);
        ok("POST", url + "/approval", "operator", null);
        assertThat(ok("POST", url + "/payment", "operator", transfer)
                        .get("status")
                        .asText())
                .isEqualTo("PAID");
        assertThat(status("POST", url + "/payment", "operator", transfer)).isEqualTo(409);

        JsonNode disputed = ok("GET", "/api/v1/operator/disputed-earnings", "operator", null);
        assertThat(disputed).hasSize(1);
        assertThat(uuid(disputed.get(0), "organisationId")).isEqualTo(kitchenOrganisation);
        assertThat(disputed.at("/0/organisation").asText())
                .isEqualTo(statement.get("organisation").asText());
        String decision = "/api/v1/operator/disputed-earnings/" + uuid(line, "id") + "/decision";
        ok("POST", decision, "operator", Map.of("amountCents", 800, "answer", "You are right"));
        clock.set(at(first.plusMonths(2).withDayOfMonth(1), "06:00"));
        statementService.closeLastMonth();
        assertThat(statementOf("bob", kitchenOrganisation).at("/0/totalCents").asInt())
                .isEqualTo(800);
    }

    @Test
    void aDeductionHasAReasonAndNobodyDecidesTheirOwnPay() throws Exception {
        String url = "/api/v1/operator/organisations/" + courier + "/deductions";
        Map<String, Object> deduction =
                Map.of("amountCents", 200, "day", first.toString(), "reason", "Lost cooling box");
        assertThat(status("POST", url, "dave", deduction)).isEqualTo(403);
        permit("dave", "FINANCE");
        assertThat(status("POST", url, "dave", deduction)).isEqualTo(403);
        ok("POST", url, "operator", deduction);
        deliveredAndMonthOver();
        JsonNode statement = statementOf("dave", courier).get(0);
        assertThat(statement.get("totalCents").asInt()).isEqualTo(150);
        assertThat(statement.toString()).contains("Lost cooling box");
    }

    @Test
    void withoutBankDetailsNothingIsPaid() throws Exception {
        deliveredAndMonthOver();
        jdbcTemplate.update("UPDATE partner.verification SET iban = NULL WHERE organisation_id = ?", courier);
        JsonNode statement = statementOf("dave", courier).get(0);
        assertThat(statement.get("payable").asBoolean()).isFalse();
        String url = "/api/v1/operator/statements/" + uuid(statement, "id");
        ok("POST", url + "/approval", "operator", null);
        assertThat(status("POST", url + "/payment", "operator", Map.of("paidOn", "2027-01-05", "bankReference", "TX")))
                .isEqualTo(409);
    }
}
