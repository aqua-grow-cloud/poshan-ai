package com.poshanai.payment.internal;

import com.poshanai.platform.PoshanProperties;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class Invoices {

    private final InvoiceRepository invoiceRepository;
    private final JdbcTemplate jdbcTemplate;
    private final PoshanProperties poshanProperties;
    private final Clock clock;

    void issueFor(Charge charge) {
        issue(charge.getUserId(), charge.getId(), null);
    }

    void issueFor(Refund refund) {
        issue(refund.getUserId(), refund.getChargeId(), refund.getId());
    }

    private void issue(UUID userId, UUID chargeId, UUID refundId) {
        // Plain SQL: a sequence would leave gaps after a rollback, and tax law wants none.
        Long number = jdbcTemplate.queryForObject(
                "UPDATE payment.invoice_counter SET last_number = last_number + 1 RETURNING last_number", Long.class);
        invoiceRepository.save(new Invoice(
                number,
                userId,
                chargeId,
                refundId,
                poshanProperties.commercial().seller(),
                clock.instant()));
    }
}
