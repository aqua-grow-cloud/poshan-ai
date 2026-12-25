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

/** Which lot of an ingredient went into a batch (BR-25). */
@Entity
@Table(schema = "fulfilment", name = "batch_lot")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BatchLot extends AssignedIdEntity {

    @Column(name = "batch_id", nullable = false, updatable = false)
    private UUID batchId;

    @Column(name = "ingredient_id", nullable = false, updatable = false)
    private UUID ingredientId;

    @Column(nullable = false, updatable = false)
    private String supplier;

    @Column(name = "lot_no", nullable = false, updatable = false)
    private String lotNo;

    @Column(name = "recorded_by", nullable = false, updatable = false)
    private UUID recordedBy;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    public BatchLot(UUID batchId, UUID ingredientId, String supplier, String lotNo, UUID recordedBy, Instant now) {
        super(Ids.newId());
        this.batchId = batchId;
        this.ingredientId = ingredientId;
        this.supplier = supplier;
        this.lotNo = lotNo;
        this.recordedBy = recordedBy;
        this.recordedAt = now;
    }

    /** The same lot in a batch that was split off. */
    public BatchLot copyTo(UUID otherBatchId) {
        return new BatchLot(otherBatchId, ingredientId, supplier, lotNo, recordedBy, recordedAt);
    }
}
