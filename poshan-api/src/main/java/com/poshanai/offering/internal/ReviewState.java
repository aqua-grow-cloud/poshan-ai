package com.poshanai.offering.internal;

import com.poshanai.offering.ContentStatus;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.OperationNotAllowedException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Where a piece of content stands between its author and the reviewer. The same for recipes, plans and references. */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReviewState {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ContentStatus status;

    @Column(name = "submitted_by")
    private UUID submittedBy;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    private String reason;

    @Column(name = "published_at")
    private Instant publishedAt;

    static ReviewState draft() {
        ReviewState state = new ReviewState();
        state.status = ContentStatus.DRAFT;
        return state;
    }

    public void requireEditable() {
        if (!status.isEditable()) {
            throw new BusinessRuleViolationException(
                    "Only a draft can be changed. Make a new version of what was published.");
        }
    }

    public void submit(UUID by, Instant now) {
        moveTo(ContentStatus.SUBMITTED);
        this.submittedBy = by;
        this.submittedAt = now;
    }

    public void backToDraft() {
        moveTo(ContentStatus.DRAFT);
    }

    public void review(boolean approve, String reason, UUID by, Instant now) {
        if (by.equals(submittedBy)) {
            throw new OperationNotAllowedException("Somebody else has to review your content.");
        }
        moveTo(approve ? ContentStatus.APPROVED : ContentStatus.CHANGES_REQUESTED);
        this.reviewedBy = by;
        this.reviewedAt = now;
        this.reason = reason;
    }

    public void publish(Instant now) {
        moveTo(ContentStatus.PUBLISHED);
        this.publishedAt = now;
    }

    public void supersede() {
        moveTo(ContentStatus.SUPERSEDED);
    }

    public void withdraw(String reason) {
        moveTo(ContentStatus.WITHDRAWN);
        this.reason = reason;
    }

    private void moveTo(ContentStatus target) {
        if (!status.canMoveTo(target)) {
            throw new BusinessRuleViolationException("This cannot go from " + status + " to " + target + ".");
        }
        this.status = target;
    }
}
