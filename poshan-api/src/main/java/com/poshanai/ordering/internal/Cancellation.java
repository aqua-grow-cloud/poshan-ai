package com.poshanai.ordering.internal;

import com.poshanai.ordering.CancellationStatus;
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
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** What somebody sent through the public cancellation page, with the moment it arrived. */
@Entity
@Table(schema = "ordering", name = "cancellation")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Cancellation extends AssignedIdEntity {

    @Column(nullable = false, updatable = false)
    private String name;

    @Column(nullable = false, updatable = false)
    private String email;

    @Column(name = "contract_no", nullable = false, updatable = false)
    private String contractNo;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CancellationStatus status;

    @Column(name = "subscription_id")
    private UUID subscriptionId;

    @Column(name = "end_week")
    private LocalDate endWeek;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Version
    private Long version;

    public Cancellation(String name, String email, String contractNo, Instant receivedAt) {
        super(Ids.newId());
        this.name = name;
        this.email = email;
        this.contractNo = contractNo;
        this.receivedAt = receivedAt;
        this.status = CancellationStatus.IN_CHECK;
    }

    /** @param by who matched it by hand, or null */
    public void applyTo(Subscription subscription, UUID by) {
        requireOpen();
        this.status = CancellationStatus.APPLIED;
        this.subscriptionId = subscription.getId();
        this.endWeek = subscription.getEndWeek();
        this.decidedBy = by;
    }

    public void refuse(UUID by) {
        requireOpen();
        this.status = CancellationStatus.REFUSED;
        this.decidedBy = by;
    }

    private void requireOpen() {
        if (status != CancellationStatus.IN_CHECK) {
            throw new BusinessRuleViolationException("This cancellation has already been decided.");
        }
    }
}
