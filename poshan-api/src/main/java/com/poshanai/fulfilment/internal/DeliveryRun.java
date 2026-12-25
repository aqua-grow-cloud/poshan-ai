package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.RunStatus;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.servicearea.DeliveryWindow;
import com.poshanai.servicearea.WindowTimes;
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

/** Boxes of one kitchen for one delivery window that one driver takes. */
@Entity
@Table(schema = "fulfilment", name = "delivery_run")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeliveryRun extends AssignedIdEntity {

    private static final int CODE_LENGTH = 6;

    /** The driver shows it in the kitchen. */
    @Column(nullable = false, updatable = false)
    private String code;

    @Column(name = "area_id", nullable = false, updatable = false)
    private UUID areaId;

    @Column(name = "kitchen_id", nullable = false, updatable = false)
    private UUID kitchenId;

    @Column(nullable = false, updatable = false)
    private LocalDate week;

    @Column(name = "service_date", nullable = false, updatable = false)
    private LocalDate serviceDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_window", nullable = false, updatable = false)
    private DeliveryWindow window;

    @Column(name = "pickup_at", nullable = false, updatable = false)
    private Instant pickupAt;

    @Column(name = "window_from", nullable = false, updatable = false)
    private Instant windowFrom;

    @Column(name = "window_to", nullable = false, updatable = false)
    private Instant windowTo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RunStatus status;

    @Column(name = "taken_over_from", updatable = false)
    private UUID takenOverFrom;

    @Column(name = "courier_id")
    private UUID courierId;

    @Column(name = "driver_id")
    private UUID driverId;

    @Column(name = "driver_name")
    private String driverName;

    /** Per delivered box, fixed when the run is accepted. */
    @Column(name = "pay_cents")
    private Integer payCents;

    @Column(name = "assigned_by")
    private UUID assignedBy;

    @Column(name = "assign_note")
    private String assignNote;

    @Column(name = "kitchen_confirmed_by")
    private UUID kitchenConfirmedBy;

    @Column(name = "kitchen_confirmed_at")
    private Instant kitchenConfirmedAt;

    @Column(name = "driver_confirmed_by")
    private UUID driverConfirmedBy;

    @Column(name = "driver_confirmed_at")
    private Instant driverConfirmedAt;

    @Column(name = "boxes_handed_over")
    private Integer boxesHandedOver;

    @Column(name = "handover_celsius")
    private BigDecimal handoverCelsius;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    private String note;

    @Version
    private Long version;

    public DeliveryRun(Box box, Instant pickupAt, WindowTimes window) {
        super(Ids.newId());
        this.code = CodeGenerator.code(CODE_LENGTH);
        this.areaId = box.getAreaId();
        this.kitchenId = box.getKitchenId();
        this.week = box.getWeek();
        this.serviceDate = box.getServiceDate();
        this.window = box.getWindow();
        this.pickupAt = pickupAt;
        this.windowFrom = window.from();
        this.windowTo = window.to();
        this.status = RunStatus.SUGGESTED;
    }

    /** A new run for boxes that this one cannot take. */
    public DeliveryRun followUp(boolean boxesAreWithDriver) {
        DeliveryRun next = new DeliveryRun();
        next.assignId(Ids.newId());
        next.code = CodeGenerator.code(CODE_LENGTH);
        next.areaId = areaId;
        next.kitchenId = kitchenId;
        next.week = week;
        next.serviceDate = serviceDate;
        next.window = window;
        next.pickupAt = pickupAt;
        next.windowFrom = windowFrom;
        next.windowTo = windowTo;
        next.status = RunStatus.SUGGESTED;
        next.takenOverFrom = boxesAreWithDriver ? getId() : null;
        return next;
    }

    public void search() {
        require(RunStatus.SUGGESTED);
        this.status = RunStatus.SEARCHING;
    }

    public void accept(UUID courierId, UUID driverId, String driverName, int payCents) {
        require(RunStatus.SEARCHING);
        this.status = RunStatus.ACCEPTED;
        this.courierId = courierId;
        this.payCents = payCents;
        drivenBy(driverId, driverName);
    }

    public void drivenBy(UUID driverId, String driverName) {
        require(RunStatus.ACCEPTED);
        this.driverId = driverId;
        this.driverName = driverName;
    }

    public void assignedBy(UUID operatorId, String note) {
        this.assignedBy = operatorId;
        this.assignNote = note;
    }

    /** The partner cannot come. Somebody else is looked for. */
    public void takeBack() {
        require(RunStatus.ACCEPTED);
        this.status = RunStatus.SEARCHING;
        this.courierId = null;
        this.driverId = null;
        this.driverName = null;
        this.payCents = null;
        this.assignedBy = null;
        this.assignNote = null;
        scansChanged();
    }

    /** What was confirmed before no longer describes what is handed over. */
    public void scansChanged() {
        this.kitchenConfirmedBy = null;
        this.kitchenConfirmedAt = null;
        this.driverConfirmedBy = null;
        this.driverConfirmedAt = null;
        this.boxesHandedOver = null;
        this.handoverCelsius = null;
    }

    public void confirmedByKitchen(UUID by, BigDecimal celsius, Instant now) {
        require(RunStatus.ACCEPTED);
        this.kitchenConfirmedBy = by;
        this.kitchenConfirmedAt = now;
        this.handoverCelsius = celsius;
    }

    public void confirmedByDriver(UUID by, Instant now) {
        require(RunStatus.ACCEPTED);
        this.driverConfirmedBy = by;
        this.driverConfirmedAt = now;
    }

    public void collected(int boxes) {
        require(RunStatus.ACCEPTED);
        this.status = RunStatus.COLLECTED;
        this.boxesHandedOver = boxes;
    }

    public void start(Instant now) {
        require(RunStatus.COLLECTED);
        this.status = RunStatus.EN_ROUTE;
        this.startedAt = now;
    }

    public void finish(String note, Instant now) {
        this.status = RunStatus.FINISHED;
        this.note = note;
        this.finishedAt = now;
    }

    public void cancel(String note) {
        this.status = RunStatus.CANCELLED;
        this.note = note;
    }

    public boolean overlaps(DeliveryRun other) {
        return pickupAt.isBefore(other.windowTo) && other.pickupAt.isBefore(windowTo);
    }

    public void require(RunStatus expected) {
        if (status != expected) {
            throw new BusinessRuleViolationException("This run is " + status + ", not " + expected + ".");
        }
    }
}
