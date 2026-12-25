package com.poshanai.ordering.internal;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Writes the audit entry in a transaction of its own, because giving up a payment has none. */
@Service
@RequiredArgsConstructor
public class PaymentExceptionLog {

    private final AuditService auditService;

    @Transactional
    public void givenUp(UUID actor, UUID customer, UUID serviceWeekId) {
        auditService.record(
                AuditAction.SERVICE_WEEK_GIVEN_UP, actor, customer, "service_week", serviceWeekId, Map.of());
    }
}
