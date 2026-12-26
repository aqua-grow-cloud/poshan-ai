package com.poshanai.payment.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface InvoiceRepository extends Repository<Invoice, UUID> {

    Invoice save(Invoice invoice);

    List<Invoice> findByUserIdOrderByIssuedAtDescNumberDesc(UUID userId);

    Optional<Invoice> findByChargeIdAndRefundIdIsNull(UUID chargeId);
}
