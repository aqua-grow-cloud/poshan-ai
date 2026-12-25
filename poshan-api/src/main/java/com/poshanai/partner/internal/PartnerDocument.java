package com.poshanai.partner.internal;

import com.poshanai.partner.CheckResult;
import com.poshanai.partner.DocumentFile;
import com.poshanai.partner.DocumentType;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import com.poshanai.platform.InvalidInputException;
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
@Table(schema = "partner", name = "document")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PartnerDocument extends AssignedIdEntity {

    @Column(name = "verification_id", nullable = false, updatable = false)
    private UUID verificationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private DocumentType type;

    @Column(name = "file_name", nullable = false, updatable = false)
    private String fileName;

    @Column(name = "content_type", nullable = false, updatable = false)
    private String contentType;

    @Column(nullable = false, updatable = false)
    private byte[] content;

    @Column(name = "issued_on", nullable = false, updatable = false)
    private LocalDate issuedOn;

    @Column(name = "expires_on", updatable = false)
    private LocalDate expiresOn;

    @Column(name = "uploaded_by", nullable = false, updatable = false)
    private UUID uploadedBy;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    @Enumerated(EnumType.STRING)
    private CheckResult result;

    @Column(name = "valid_until")
    private LocalDate validUntil;

    @Column(name = "checked_by")
    private UUID checkedBy;

    @Column(name = "checked_at")
    private Instant checkedAt;

    /** The last expiry warning that was sent: 30 or 7 days before. */
    @Column(name = "warned_days")
    private Integer warnedDays;

    @Version
    private Long version;

    public PartnerDocument(
            UUID verificationId,
            DocumentType type,
            DocumentFile file,
            LocalDate issuedOn,
            LocalDate expiresOn,
            UUID uploadedBy,
            Instant now) {
        super(Ids.newId());
        this.verificationId = verificationId;
        this.type = type;
        this.fileName = file.fileName();
        this.contentType = file.contentType();
        this.content = file.content();
        this.issuedOn = issuedOn;
        this.expiresOn = expiresOn;
        this.uploadedBy = uploadedBy;
        this.uploadedAt = now;
    }

    public void check(CheckResult result, LocalDate validUntil, UUID checkedBy, Instant now) {
        if (result == CheckResult.PASSED && validUntil == null) {
            throw new InvalidInputException("State until when this document counts.");
        }
        if (validUntil != null && expiresOn != null && validUntil.isAfter(expiresOn)) {
            throw new InvalidInputException("A document cannot count for longer than it is valid.");
        }
        this.result = result;
        this.validUntil = result == CheckResult.PASSED ? validUntil : null;
        this.checkedBy = checkedBy;
        this.checkedAt = now;
        this.warnedDays = null;
    }

    public boolean countsOn(LocalDate day) {
        return result == CheckResult.PASSED && !validUntil.isBefore(day);
    }

    public void warned(int days) {
        this.warnedDays = days;
    }
}
