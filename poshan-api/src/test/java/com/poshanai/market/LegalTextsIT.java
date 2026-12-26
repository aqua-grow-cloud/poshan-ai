package com.poshanai.market;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;

/** Each country has its own terms and privacy notice, readable by everybody, and drafts say that they are drafts. */
class LegalTextsIT extends CommercialIntegrationTest {

    @ParameterizedTest
    @CsvSource({"DE,Germany", "IN,India"})
    void everybodyCanReadTheTextsOfACountry(String market, String name) throws Exception {
        JsonNode legal = json(get("/api/v1/markets/" + market + "/legal"));

        assertThat(legal.get("market").asText()).isEqualTo(market);
        for (String field : new String[] {"customerTerms", "partnerTerms", "privacy"}) {
            JsonNode text = legal.get(field);
            assertThat(text.get("version").asText()).startsWith(market + "-").contains("draft");
            assertThat(text.get("draft").asBoolean()).isTrue();
            assertThat(text.get("text").asText()).contains(name).contains("# ");
        }
        for (String field : new String[] {"seller", "companyDetails", "customerCare", "complaintsContact"}) {
            assertThat(legal.get(field).asText()).as(field).isNotBlank();
        }
    }

    @Test
    void anUnknownCountryHasNone() throws Exception {
        assertThat(get("/api/v1/markets/FR/legal").statusCode()).isEqualTo(400);
        assertThat(get("/api/v1/markets/..%2F..%2FDE/legal").statusCode()).isGreaterThanOrEqualTo(400);
    }

    @Test
    void aPartnerAcceptsTheTermsOfTheirOwnCountry() throws Exception {
        UUID organisation = organisation("alice", "NUTRITIONIST", "Alice");
        UUID verification = verificationOf("alice", organisation, null);
        String submit = "/api/v1/verifications/" + verification + "/submit";

        String indian = "{\"termsVersion\":\"" + terms("IN", LegalDocument.PARTNER_TERMS) + "\"}";
        assertThat(call("POST", submit, "alice", indian).body()).contains("terms have changed");

        submitComplete("alice", verification, "NUTRITIONIST");
        assertThat(acceptedBy("alice", "PARTNER_TERMS")).containsExactly(terms("DE", LegalDocument.PARTNER_TERMS));
    }
}
