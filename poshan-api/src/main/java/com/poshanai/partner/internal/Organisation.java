package com.poshanai.partner.internal;

import com.poshanai.partner.OrganisationType;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "partner", name = "organisation")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Organisation extends AssignedIdEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private OrganisationType type;

    /** The country code of the market. */
    @Column(nullable = false, updatable = false)
    private String market;

    @Column(nullable = false)
    private String name;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    private Organisation(String market, OrganisationType type, String name, UUID createdBy, Instant now) {
        super(Ids.newId());
        this.market = market;
        this.type = type;
        this.name = name;
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Organisation create(String market, OrganisationType type, String name, UUID createdBy, Instant now) {
        return new Organisation(market, type, name, createdBy, now);
    }
}
