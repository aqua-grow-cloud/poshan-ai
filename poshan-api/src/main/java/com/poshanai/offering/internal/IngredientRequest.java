package com.poshanai.offering.internal;

import com.poshanai.offering.RequestStatus;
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

@Entity
@Table(schema = "offering", name = "ingredient_request")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IngredientRequest extends AssignedIdEntity {

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Column(nullable = false, updatable = false)
    private String name;

    @Column(nullable = false, updatable = false)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RequestStatus status;

    /** The ingredient that answers the request: a new one, or one that was there under another name. */
    @Column(name = "ingredient_id")
    private UUID ingredientId;

    private String answer;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private Long version;

    public IngredientRequest(UUID organisationId, String name, String note, Instant now) {
        super(Ids.newId());
        this.organisationId = organisationId;
        this.name = name;
        this.note = note;
        this.status = RequestStatus.OPEN;
        this.createdAt = now;
    }

    public void answer(UUID ingredientId, String answer) {
        if (status != RequestStatus.OPEN) {
            throw new BusinessRuleViolationException("This request has already been answered.");
        }
        this.status = ingredientId == null ? RequestStatus.REFUSED : RequestStatus.ADDED;
        this.ingredientId = ingredientId;
        this.answer = answer;
    }
}
