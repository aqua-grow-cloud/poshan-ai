package com.poshanai.audit.internal;

import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Insert-only on purpose: there is no way to read, update or delete audit events through the application. */
public interface AuditEventRepository extends Repository<AuditEvent, UUID> {

    AuditEvent save(AuditEvent event);
}
