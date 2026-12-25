package com.poshanai.offering.internal;

import com.poshanai.offering.ReferenceInput;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A link to somebody else's public work. It holds no copy, and nothing turns it into a recipe or a meal (BR-07). */
@Entity
@Table(schema = "offering", name = "reference")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reference extends AssignedIdEntity {

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Embedded
    private ReviewState review;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String creator;

    @Column(nullable = false)
    private String link;

    @Column(nullable = false)
    private String description;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    public Reference(UUID organisationId, ReferenceInput input, Instant now) {
        super(Ids.newId());
        this.organisationId = organisationId;
        this.review = ReviewState.draft();
        write(input, now);
    }

    public void edit(ReferenceInput input, Instant now) {
        review.requireEditable();
        write(input, now);
    }

    private void write(ReferenceInput input, Instant now) {
        this.title = input.title().strip();
        this.creator = input.creator().strip();
        this.link = input.link().strip();
        this.description = input.description().strip();
        this.updatedAt = now;
    }
}
