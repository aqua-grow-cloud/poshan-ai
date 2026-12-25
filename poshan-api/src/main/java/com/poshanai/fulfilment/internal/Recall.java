package com.poshanai.fulfilment.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A lot that must not be used or eaten. */
@Entity
@Table(schema = "fulfilment", name = "recall")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Recall extends AssignedIdEntity {

    @Column(name = "ingredient_id", nullable = false, updatable = false)
    private UUID ingredientId;

    @Column(name = "lot_no", nullable = false, updatable = false)
    private String lotNo;

    @Column(nullable = false, updatable = false)
    private String reason;

    @Column(name = "started_by", nullable = false, updatable = false)
    private UUID startedBy;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    public Recall(UUID ingredientId, String lotNo, String reason, UUID startedBy, Instant now) {
        super(Ids.newId());
        this.ingredientId = ingredientId;
        this.lotNo = lotNo;
        this.reason = reason;
        this.startedBy = startedBy;
        this.startedAt = now;
    }
}
