package com.poshanai.payment;

import com.poshanai.identity.AccountView;
import com.poshanai.payment.internal.Charge;
import com.poshanai.payment.internal.ChargeRepository;
import com.poshanai.payment.internal.Invoice;
import com.poshanai.payment.internal.InvoiceRepository;
import com.poshanai.payment.internal.RefundRepository;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final ChargeRepository chargeRepository;
    private final RefundRepository refundRepository;

    @Transactional(readOnly = true)
    public List<InvoiceView> mine(AccountView caller) {
        return invoiceRepository.findByUserIdOrderByIssuedAtDescNumberDesc(caller.id()).stream()
                .map(this::toView)
                .toList();
    }

    private InvoiceView toView(Invoice invoice) {
        Charge charge = chargeRepository.findById(invoice.getChargeId()).orElseThrow();
        List<MoneyLine> lines = invoice.getRefundId() == null
                ? List.copyOf(charge.getLines())
                : refundRepository
                        .findById(invoice.getRefundId())
                        .map(refund -> refund.getLines().stream()
                                .map(line -> new MoneyLine(line.description(), -line.amountCents(), line.taxPercent()))
                                .toList())
                        .orElseThrow();
        return new InvoiceView(
                invoice.getId(),
                invoice.fullNumber(),
                charge.getMarket(),
                invoice.getKind(),
                invoice.getIssuedAt(),
                invoice.getSeller(),
                charge.getRecipient(),
                invoice.getPlace(),
                invoice.getServiceCode(),
                invoice.getNote(),
                invoice.getRefundId() == null
                        ? null
                        : invoiceRepository
                                .findByChargeIdAndRefundIdIsNull(charge.getId())
                                .map(corrected ->
                                        new InvoiceView.Reference(corrected.fullNumber(), corrected.getIssuedAt()))
                                .orElse(null),
                lines,
                TaxPart.of(lines, invoice.taxShareNames()),
                lines.stream().mapToInt(MoneyLine::amountCents).sum());
    }
}
