package com.poshanai.offering.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A plan across all its versions. */
@Entity
@Table(schema = "offering", name = "plan")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Plan extends AssignedIdEntity {

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Column(name = "retired_from")
    private LocalDate retiredFrom;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private Long version;

    public Plan(UUID organisationId, Instant now) {
        super(Ids.newId());
        this.organisationId = organisationId;
        this.createdAt = now;
    }

    public void retire(LocalDate from) {
        if (retiredFrom != null) {
            throw new BusinessRuleViolationException("This plan already ends on " + retiredFrom + ".");
        }
        this.retiredFrom = from;
    }

    public boolean runsIn(LocalDate week) {
        return retiredFrom == null || week.isBefore(retiredFrom);
    }
}
