package com.poshanai.fulfilment.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import com.poshanai.servicearea.DeliveryWindow;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One customer's portion in a batch. Inactive links are the history of who was asked before. */
@Entity
@Table(schema = "fulfilment", name = "batch_meal")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BatchMeal extends AssignedIdEntity {

    @Column(name = "batch_id", nullable = false, updatable = false)
    private UUID batchId;

    @Column(name = "customer_meal_id", nullable = false, updatable = false)
    private UUID customerMealId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_window", nullable = false, updatable = false)
    private DeliveryWindow window;

    @Column(nullable = false)
    private boolean active = true;

    @Version
    private Long version;

    public BatchMeal(UUID batchId, UUID customerMealId, UUID userId, DeliveryWindow window) {
        super(Ids.newId());
        this.batchId = batchId;
        this.customerMealId = customerMealId;
        this.userId = userId;
        this.window = window;
    }

    public void end() {
        this.active = false;
    }
}
