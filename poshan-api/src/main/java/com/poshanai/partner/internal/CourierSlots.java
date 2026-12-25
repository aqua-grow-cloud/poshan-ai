package com.poshanai.partner.internal;

import com.poshanai.partner.CourierSlot;
import com.poshanai.servicearea.DeliveryWindow;
import java.time.DayOfWeek;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** The table of times. Plain SQL: rows without an identity of their own that are always replaced as a set. */
@Component
@RequiredArgsConstructor
public class CourierSlots {

    private final JdbcTemplate jdbcTemplate;

    public List<CourierSlot> of(UUID organisationId) {
        return jdbcTemplate.query(
                "SELECT area_id, delivery_window, weekday FROM partner.courier_availability WHERE organisation_id = ?"
                        + " ORDER BY area_id, delivery_window, weekday",
                (row, number) -> new CourierSlot(
                        row.getObject(1, UUID.class),
                        DeliveryWindow.valueOf(row.getString(2)),
                        DayOfWeek.valueOf(row.getString(3))),
                organisationId);
    }

    public void replace(UUID organisationId, Set<CourierSlot> slots) {
        jdbcTemplate.update("DELETE FROM partner.courier_availability WHERE organisation_id = ?", organisationId);
        slots.forEach(slot -> jdbcTemplate.update(
                "INSERT INTO partner.courier_availability (organisation_id, area_id, delivery_window, weekday)"
                        + " VALUES (?, ?, ?, ?)",
                organisationId,
                slot.areaId(),
                slot.window().name(),
                slot.weekday().name()));
    }

    /** Everybody who works in the area at any time. */
    public List<UUID> organisationsIn(UUID areaId) {
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT organisation_id FROM partner.courier_availability WHERE area_id = ?"
                        + " ORDER BY organisation_id",
                UUID.class,
                areaId);
    }

    public List<UUID> organisationsFor(CourierSlot slot) {
        return jdbcTemplate.queryForList(
                "SELECT organisation_id FROM partner.courier_availability"
                        + " WHERE area_id = ? AND delivery_window = ? AND weekday = ? ORDER BY organisation_id",
                UUID.class,
                slot.areaId(),
                slot.window().name(),
                slot.weekday().name());
    }
}
