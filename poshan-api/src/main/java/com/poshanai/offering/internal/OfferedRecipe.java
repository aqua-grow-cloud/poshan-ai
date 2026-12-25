package com.poshanai.offering.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A recipe across all its versions. */
@Entity
@Table(schema = "offering", name = "recipe")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OfferedRecipe extends AssignedIdEntity {

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Column(nullable = false)
    private boolean shared;

    @Column(name = "safety_blocked_at")
    private Instant safetyBlockedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private Long version;

    public OfferedRecipe(UUID organisationId, Instant now) {
        super(Ids.newId());
        this.organisationId = organisationId;
        this.createdAt = now;
    }

    public void share(boolean shared) {
        this.shared = shared;
    }

    public void blockForSafety(Instant now) {
        this.safetyBlockedAt = now;
    }
}
