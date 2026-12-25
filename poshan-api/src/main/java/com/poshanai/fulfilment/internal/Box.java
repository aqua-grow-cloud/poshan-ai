package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.BoxStatus;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.servicearea.DeliveryWindow;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Everything one kitchen sends to one customer in one delivery window. */
@Entity
@Table(schema = "fulfilment", name = "box")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Box extends AssignedIdEntity {

    @Column(nullable = false, updatable = false)
    private String code;

    @Column(name = "kitchen_id", nullable = false, updatable = false)
    private UUID kitchenId;

    @Column(name = "area_id", nullable = false, updatable = false)
    private UUID areaId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "first_name", nullable = false, updatable = false)
    private String firstName;

    @Column(nullable = false, updatable = false)
    private LocalDate week;

    @Column(name = "service_date", nullable = false, updatable = false)
    private LocalDate serviceDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_window", nullable = false, updatable = false)
    private DeliveryWindow window;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BoxStatus status;

    /** A meal that is already inside must come out again before the box may leave. */
    @Column(name = "needs_check", nullable = false)
    private boolean needsCheck;

    private BigDecimal celsius;

    @Column(name = "packed_by")
    private UUID packedBy;

    @Column(name = "packed_at")
    private Instant packedAt;

    @Version
    private Long version;

    public Box(String code, Batch batch, BatchMeal meal, String firstName) {
        super(Ids.newId());
        this.code = code;
        this.kitchenId = batch.getKitchenId();
        this.areaId = batch.getAreaId();
        this.userId = meal.getUserId();
        this.firstName = firstName;
        this.week = batch.getWeek();
        this.serviceDate = batch.getServiceDate();
        this.window = meal.getWindow();
        this.status = BoxStatus.OPEN;
    }

    public void pack(BigDecimal celsius, UUID by, Instant now) {
        require(BoxStatus.OPEN);
        this.status = BoxStatus.PACKED;
        this.celsius = celsius;
        this.packedBy = by;
        this.packedAt = now;
    }

    public void handOver() {
        require(BoxStatus.PACKED);
        if (needsCheck) {
            throw new BusinessRuleViolationException(
                    "A meal of box " + code + " was stopped. Take it out and confirm that first.");
        }
        this.status = BoxStatus.HANDED_OVER;
    }

    public void cancel() {
        this.status = BoxStatus.CANCELLED;
    }

    public void mustBeChecked(boolean needsCheck) {
        this.needsCheck = needsCheck;
    }

    public void require(BoxStatus expected) {
        if (status != expected) {
            throw new BusinessRuleViolationException("Box " + code + " is " + status + ", not " + expected + ".");
        }
    }
}
