package com.poshanai.payment.internal;

import com.poshanai.market.Market;
import com.poshanai.market.MarketService;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class Invoices {

    private final InvoiceRepository invoiceRepository;
    private final ChargeRepository chargeRepository;
    private final MarketService marketService;
    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    void issueFor(Charge charge) {
        issue(charge, null, null);
    }

    void issueFor(Refund refund) {
        issue(
                chargeRepository.findById(refund.getChargeId()).orElseThrow(),
                refund,
                invoiceRepository
                        .findByChargeIdAndRefundIdIsNull(refund.getChargeId())
                        .orElse(null));
    }

    private void issue(Charge charge, Refund refund, Invoice corrected) {
        Market market = marketService.require(charge.getMarket());
        String series = market.invoiceSeries(market.today(clock));
        // Plain SQL: a sequence would leave gaps after a rollback, and tax law wants none.
        Long number = jdbcTemplate.queryForObject("""
                INSERT INTO payment.invoice_series AS counter (series, last_number) VALUES (?, 1)
                ON CONFLICT (series) DO UPDATE SET last_number = counter.last_number + 1
                RETURNING last_number""", Long.class, series);
        invoiceRepository.save(new Invoice(series, number, charge, refund, corrected, market, clock.instant()));
    }
}
