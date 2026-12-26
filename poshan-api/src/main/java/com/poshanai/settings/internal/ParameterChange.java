package com.poshanai.settings.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.OperationNotAllowedException;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.ChangeStatus;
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

@Entity
@Table(schema = "settings", name = "parameter_change")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ParameterChange extends AssignedIdEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private BusinessParameter parameter;

    /** Null: for every market without a value of its own. */
    @Column(updatable = false)
    private String market;

    /** Null: for every area without a value of its own. */
    @Column(name = "area_id", updatable = false)
    private UUID areaId;

    @Column(nullable = false, updatable = false)
    private String value;

    @Column(name = "previous_value", nullable = false, updatable = false)
    private String previousValue;

    @Column(name = "effective_from", nullable = false, updatable = false)
    private LocalDate effectiveFrom;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChangeStatus status;

    @Column(name = "proposed_by", nullable = false, updatable = false)
    private UUID proposedBy;

    @Column(name = "proposed_at", nullable = false, updatable = false)
    private Instant proposedAt;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Version
    private Long version;

    public static ParameterChange propose(
            BusinessParameter parameter,
            String market,
            UUID areaId,
            String value,
            String previousValue,
            LocalDate effectiveFrom,
            UUID proposedBy,
            Instant now) {
        ParameterChange change = new ParameterChange(Ids.newId());
        change.parameter = parameter;
        change.market = market;
        change.areaId = areaId;
        change.value = value;
        change.previousValue = previousValue;
        change.effectiveFrom = effectiveFrom;
        change.status = ChangeStatus.PROPOSED;
        change.proposedBy = proposedBy;
        change.proposedAt = now;
        return change;
    }

    private ParameterChange(UUID id) {
        super(id);
    }

    public void decide(boolean approve, UUID decidedBy, Instant now) {
        if (status != ChangeStatus.PROPOSED) {
            throw new BusinessRuleViolationException("This change has already been decided.");
        }
        if (decidedBy.equals(proposedBy)) {
            throw new OperationNotAllowedException("Somebody else has to decide on your change.");
        }
        this.status = approve ? ChangeStatus.APPROVED : ChangeStatus.REJECTED;
        this.decidedBy = decidedBy;
        this.decidedAt = now;
    }
}
