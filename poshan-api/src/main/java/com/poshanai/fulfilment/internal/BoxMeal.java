package com.poshanai.fulfilment.internal;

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

@Entity
@Table(schema = "fulfilment", name = "box_meal")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BoxMeal extends AssignedIdEntity {

    @Column(name = "box_id", nullable = false, updatable = false)
    private UUID boxId;

    @Column(name = "customer_meal_id", nullable = false, updatable = false)
    private UUID customerMealId;

    @Column(name = "batch_id", nullable = false)
    private UUID batchId;

    /** Printed on the label of this portion. */
    @Column(nullable = false, updatable = false)
    private String code;

    @Column(name = "packed_at")
    private Instant packedAt;

    @Column(nullable = false)
    private boolean removed;

    @Version
    private Long version;

    public BoxMeal(UUID boxId, UUID customerMealId, UUID batchId, String code) {
        super(Ids.newId());
        this.boxId = boxId;
        this.customerMealId = customerMealId;
        this.batchId = batchId;
        this.code = code;
    }

    public void packed(Instant now) {
        this.packedAt = now;
    }

    public void remove() {
        this.removed = true;
    }

    public void moveTo(UUID batchId) {
        this.batchId = batchId;
    }
}
