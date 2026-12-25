package com.poshanai.audit;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the audit log, oldest first. It checks no permission: only the module that administers the service may use
 * it. Plain SQL, so that the entity stays insert-only.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AuditLog {

    private static final int MAX_ENTRIES = 500;

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    @Transactional(readOnly = true)
    public List<AuditEntryView> search(AuditCriteria criteria) {
        List<Object> values = new ArrayList<>();
        StringBuilder where = new StringBuilder("TRUE");
        add(where, values, " AND target_id = ?", criteria.targetId());
        add(where, values, " AND actor_user_id = ?", criteria.actorUserId());
        add(where, values, " AND action = ?", criteria.action());
        add(where, values, " AND occurred_at >= ?", criteria.from() == null ? null : Timestamp.from(criteria.from()));
        add(where, values, " AND occurred_at < ?", criteria.to() == null ? null : Timestamp.from(criteria.to()));
        return jdbcTemplate.query(
                "SELECT * FROM (SELECT id, occurred_at, action, actor_user_id, organisation_id, target_type, target_id,"
                        + " metadata::text AS metadata FROM audit.audit_event WHERE " + where
                        + " ORDER BY occurred_at DESC, id DESC LIMIT " + MAX_ENTRIES + ") latest"
                        + " ORDER BY occurred_at, id",
                (row, number) -> new AuditEntryView(
                        row.getObject("id", UUID.class),
                        row.getTimestamp("occurred_at").toInstant(),
                        row.getString("action"),
                        row.getObject("actor_user_id", UUID.class),
                        row.getObject("organisation_id", UUID.class),
                        row.getString("target_type"),
                        row.getObject("target_id", UUID.class),
                        details(row.getString("metadata"))),
                values.toArray());
    }

    private Map<String, String> details(String metadata) {
        Map<String, String> details = new TreeMap<>();
        jsonMapper
                .readTree(metadata)
                .properties()
                .forEach(entry -> details.put(entry.getKey(), entry.getValue().asText()));
        return details;
    }

    private static void add(StringBuilder where, List<Object> values, String condition, Object value) {
        if (value != null) {
            where.append(condition);
            values.add(value);
        }
    }
}
