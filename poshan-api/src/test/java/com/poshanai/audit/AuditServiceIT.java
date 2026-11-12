package com.poshanai.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.poshanai.support.IntegrationTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

class AuditServiceIT extends IntegrationTest {

    @Autowired
    private AuditService auditService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void recordingWithoutATransactionIsAProgrammingError() {
        assertThatThrownBy(
                        () -> auditService.record(AuditAction.FAMILY_CREATED, null, null, "family_group", null, null))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
    }

    @Test
    void anEventRollsBackWithTheBusinessTransaction() {
        UUID target = UUID.randomUUID();

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
                    auditService.record(AuditAction.FAMILY_CREATED, null, null, "family_group", target, Map.of());
                    throw new IllegalStateException("business step failed");
                }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(count(target)).isZero();
    }

    @Test
    void storedEventsCannotBeChangedOrDeleted() {
        UUID target = UUID.randomUUID();
        transactionTemplate.executeWithoutResult(status -> auditService.record(
                AuditAction.FAMILY_CREATED, null, UUID.randomUUID(), "family_group", target, Map.of("name", "Test")));
        assertThat(count(target)).isEqualTo(1);

        assertThatThrownBy(() ->
                        jdbcTemplate.update("UPDATE audit.audit_event SET action = 'X' WHERE target_id = ?", target))
                .hasMessageContaining("insert-only");
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM audit.audit_event WHERE target_id = ?", target))
                .hasMessageContaining("insert-only");
        assertThat(count(target)).isEqualTo(1);
    }

    private int count(UUID target) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM audit.audit_event WHERE target_id = ?", Integer.class, target);
    }
}
