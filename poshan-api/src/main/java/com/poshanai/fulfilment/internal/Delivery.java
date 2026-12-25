package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.DeliveryFailure;
import com.poshanai.fulfilment.DeliveryProof;
import com.poshanai.fulfilment.DeliveryStatus;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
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

/** The way of one box to its door. Every box has its own record, also when it travels with others. */
@Entity
@Table(schema = "fulfilment", name = "delivery")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Delivery extends AssignedIdEntity {

    @Column(name = "box_id", nullable = false, updatable = false)
    private UUID boxId;

    @Column(name = "run_id", nullable = false)
    private UUID runId;

    @Column(name = "stop_no", nullable = false)
    private int stopNo;

    /** The only part of the address that partners see before they accept. */
    @Column(nullable = false, updatable = false)
    private String postcode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeliveryStatus status;

    @Column(name = "handover_code", nullable = false, updatable = false)
    private String handoverCode;

    @Column(name = "wrong_codes", nullable = false)
    private int wrongCodes;

    @Column(name = "kitchen_scanned_at")
    private Instant kitchenScannedAt;

    @Column(name = "driver_scanned_at")
    private Instant driverScannedAt;

    @Column(name = "expected_at")
    private Instant expectedAt;

    @Column(name = "contacted_at")
    private Instant contactedAt;

    @Enumerated(EnumType.STRING)
    private DeliveryProof proof;

    private byte[] photo;

    @Column(name = "photo_type")
    private String photoType;

    @Enumerated(EnumType.STRING)
    private DeliveryFailure failure;

    private String note;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "finished_by")
    private UUID finishedBy;

    @Version
    private Long version;

    public Delivery(UUID boxId, UUID runId, int stopNo, String postcode) {
        super(Ids.newId());
        this.boxId = boxId;
        this.runId = runId;
        this.stopNo = stopNo;
        this.postcode = postcode;
        this.status = DeliveryStatus.WAITING;
        this.handoverCode = CodeGenerator.digits(4);
    }

    public void moveTo(UUID runId, int stopNo) {
        this.runId = runId;
        this.stopNo = stopNo;
        this.kitchenScannedAt = null;
        this.driverScannedAt = null;
    }

    public void at(int stopNo) {
        this.stopNo = stopNo;
    }

    public void scannedByKitchen(Instant now) {
        this.kitchenScannedAt = now;
    }

    public void scannedByDriver(Instant now) {
        this.driverScannedAt = now;
    }

    public void collected() {
        this.status = DeliveryStatus.COLLECTED;
    }

    public void start(Instant expectedAt) {
        this.status = DeliveryStatus.EN_ROUTE;
        this.expectedAt = expectedAt;
    }

    public void expect(Instant expectedAt) {
        this.expectedAt = expectedAt;
    }

    /** The first attempt counts: from then on the waiting time runs. */
    public void contacted(Instant now) {
        requireOnTheWay();
        if (contactedAt == null) {
            this.contactedAt = now;
        }
    }

    public void wrongCode() {
        this.wrongCodes++;
    }

    public void delivered(DeliveryProof proof, UUID by, Instant at) {
        requireOnTheWay();
        this.status = DeliveryStatus.DELIVERED;
        this.proof = proof;
        this.finishedBy = by;
        this.finishedAt = at;
    }

    public void failed(DeliveryFailure failure, String note, UUID by, Instant at) {
        requireOnTheWay();
        this.status = DeliveryStatus.FAILED;
        this.failure = failure;
        this.note = note;
        this.finishedBy = by;
        this.finishedAt = at;
    }

    public void cancel(String note, Instant now) {
        this.status = DeliveryStatus.CANCELLED;
        this.note = note;
        this.finishedAt = now;
    }

    public void remark(String note) {
        this.note = note;
    }

    public void attach(String photoType, byte[] photo) {
        this.photoType = photoType;
        this.photo = photo;
    }

    public void requireOnTheWay() {
        if (status != DeliveryStatus.EN_ROUTE) {
            throw new BusinessRuleViolationException("This stop is " + status + ".");
        }
    }
}
