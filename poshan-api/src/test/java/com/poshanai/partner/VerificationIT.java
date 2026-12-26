package com.poshanai.partner;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.market.LegalDocument;
import com.poshanai.support.CommercialIntegrationTest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Checking partners: nothing is approved without its documents, and nobody checks themselves. */
class VerificationIT extends CommercialIntegrationTest {

    private static final String VERIFICATIONS = "/api/v1/verifications/";
    private static final String OPERATOR = "/api/v1/operator/verifications";

    @Autowired
    private PartnerEligibilityService partnerEligibilityService;

    @Autowired
    private DocumentExpiryJob documentExpiryJob;

    @BeforeEach
    void anArea() throws Exception {
        area("Stuttgart", "70173");
        permit("operator", "OPERATIONS");
    }

    @Test
    void aKitchenGetsWorkOnlyAfterEveryMandatoryDocumentWasChecked() throws Exception {
        UUID organisation = organisation("alice", "KITCHEN", "Kitchens");
        UUID kitchen = kitchen("alice", organisation, "West", "70173");
        UUID verification = verificationOf("alice", organisation, kitchen);
        LocalDate today = LocalDate.now();
        assertThat(submit("alice", verification)).isEqualTo(409);
        submitComplete("alice", verification, "KITCHEN");

        assertThat(decide("operator", verification, "APPROVED").body()).contains("HYGIENE_PLAN");
        passAllDocuments("operator", verification, today.plusDays(100));
        assertThat(decide("operator", verification, "APPROVED").statusCode()).isEqualTo(200);

        assertThat(partnerEligibilityService.kitchenMayWork(kitchen, today)).isTrue();
        // A document that has ended by then stops the kitchen without anybody doing anything.
        assertThat(partnerEligibilityService.kitchenMayWork(kitchen, today.plusDays(101)))
                .isFalse();
        assertThat(mailer.await("alice@poshan.test", "Decision").text()).contains("APPROVED", "Checked by a test");
        assertThat(audited("PARTNER_DECIDED", verification)).isEqualTo(1);
    }

    @Test
    void aSuspendedPartnerSeesTheReasonAndGetsNoWork() throws Exception {
        UUID courier = approvedOrganisation("bob", "DELIVERY", "Bikes");
        UUID verification = verificationOf("bob", courier, null);
        assertThat(partnerEligibilityService.mayDeliverChilled(courier, LocalDate.now()))
                .isTrue();

        assertThat(decide("operator", verification, "SUSPENDED").statusCode()).isEqualTo(200);

        assertThat(partnerEligibilityService.mayDeliverChilled(courier, LocalDate.now()))
                .isFalse();
        JsonNode mine = ok("GET", "/api/v1/organisations/" + courier + "/verifications", "bob", null)
                .get(0);
        assertThat(mine.get("status").asText()).isEqualTo("SUSPENDED");
        assertThat(mine.get("reason").asText()).isEqualTo("Checked by a test");
        assertThat(decide("operator", verification, "APPROVED").statusCode()).isEqualTo(200);
        assertThat(decide("operator", verification, "REJECTED").statusCode()).isEqualTo(409);
    }

    @Test
    void aDeliveryPartnerWithoutInsulatedTransportGetsNoChilledFood() throws Exception {
        UUID courier = approvedOrganisation("bob", "DELIVERY", "Bikes");
        jdbcTemplate.update(
                "UPDATE partner.verification SET insulated_transport = FALSE WHERE organisation_id = ?", courier);

        assertThat(partnerEligibilityService.organisationMayWork(courier, LocalDate.now()))
                .isTrue();
        assertThat(partnerEligibilityService.mayDeliverChilled(courier, LocalDate.now()))
                .isFalse();
    }

    @Test
    void nobodyDecidesAboutTheirOwnOrganisation() throws Exception {
        permit("alice", "OPERATIONS");
        UUID nutritionist = organisation("alice", "NUTRITIONIST", "Alice");
        UUID verification = verificationOf("alice", nutritionist, null);
        submitComplete("alice", verification, "NUTRITIONIST");

        assertThat(decide("alice", verification, "REJECTED").statusCode()).isEqualTo(403);
    }

    @Test
    void anotherPartnerFindsNothing() throws Exception {
        UUID mine = organisation("alice", "NUTRITIONIST", "Alice");
        UUID verification = verificationOf("alice", mine, null);
        upload("alice", verification, "QUALIFICATION", "application/pdf", PDF);
        UUID document = jdbcTemplate.queryForObject("SELECT id FROM partner.document", UUID.class);
        organisation("bob", "NUTRITIONIST", "Bob");

        assertThat(status("GET", "/api/v1/organisations/" + mine + "/verifications", "bob", null))
                .isEqualTo(404);
        assertThat(status("PUT", VERIFICATIONS + verification + "/details", "bob", details()))
                .isEqualTo(404);
        assertThat(upload("bob", verification, "OTHER", "application/pdf", PDF).statusCode())
                .isEqualTo(404);
        assertThat(submit("bob", verification)).isEqualTo(404);
        assertThat(status("GET", VERIFICATIONS + verification + "/documents/" + document, "bob", null))
                .isEqualTo(404);
        assertThat(status("GET", OPERATOR + "?status=DRAFT", "bob", null)).isEqualTo(403);
        assertThat(decide("bob", verification, "APPROVED").statusCode()).isEqualTo(403);
        assertThat(count(
                        "SELECT count(*) FROM audit.audit_event WHERE action = 'ACCESS_REFUSED' AND target_id = ?"
                                + " AND actor_user_id = ?",
                        mine,
                        userId("bob")))
                .isGreaterThanOrEqualTo(4);
        assertThat(status("GET", VERIFICATIONS + verification + "/documents/" + document, "alice", null))
                .isEqualTo(200);
    }

    @Test
    void openingADocumentAsStaffIsOnRecord() throws Exception {
        UUID verification = verificationOf("alice", organisation("alice", "NUTRITIONIST", "Alice"), null);
        upload("alice", verification, "QUALIFICATION", "application/pdf", PDF);
        UUID document = jdbcTemplate.queryForObject("SELECT id FROM partner.document", UUID.class);

        HttpResponse<String> file =
                call("GET", VERIFICATIONS + verification + "/documents/" + document, "operator", null);

        assertThat(file.body()).startsWith("%PDF");
        assertThat(file.headers().firstValue("Content-Disposition").orElseThrow())
                .startsWith("attachment");
        assertThat(audited("PARTNER_DOCUMENT_READ", verification)).isEqualTo(1);
    }

    @Test
    void onlyRealDocumentsAreAccepted() throws Exception {
        UUID verification = verificationOf("alice", organisation("alice", "NUTRITIONIST", "Alice"), null);

        assertThat(upload("alice", verification, "OTHER", "application/pdf", "<html>".getBytes(StandardCharsets.UTF_8))
                        .statusCode())
                .isEqualTo(400);
        assertThat(upload("alice", verification, "OTHER", "text/html", PDF).statusCode())
                .isEqualTo(400);
    }

    @Test
    void theAccountNumberIsCheckedAndNeverShownInFull() throws Exception {
        UUID verification = verificationOf("alice", organisation("alice", "NUTRITIONIST", "Alice"), null);
        Map<String, Object> wrong = details();
        wrong.put("iban", "DE89370400440532013001");
        assertThat(status("PUT", VERIFICATIONS + verification + "/details", "alice", wrong))
                .isEqualTo(400);

        HttpResponse<String> saved = call("PUT", VERIFICATIONS + verification + "/details", "alice", details());
        assertThat(saved.body()).contains("\"accountEnding\":\"3000\"").doesNotContain(IBAN);
    }

    @Test
    void ownersAreWarnedOnceBeforeADocumentEnds() throws Exception {
        UUID courier = approvedOrganisation("bob", "DELIVERY", "Bikes");
        jdbcTemplate.update("UPDATE partner.document SET valid_until = current_date + 20 WHERE type = 'INSURANCE'");

        documentExpiryJob.run();
        documentExpiryJob.run();

        assertThat(mailer.await("bob@poshan.test", "ends soon").text()).contains("INSURANCE");
        Thread.sleep(300);
        assertThat(mailer.to("bob@poshan.test").stream()
                        .filter(mail -> mail.subject().contains("ends soon")))
                .hasSize(1);
        assertThat(courier).isNotNull();
    }

    private int submit(String user, UUID verification) throws Exception {
        return status(
                "POST",
                VERIFICATIONS + verification + "/submit",
                user,
                Map.of("termsVersion", terms("DE", LegalDocument.PARTNER_TERMS)));
    }
}
