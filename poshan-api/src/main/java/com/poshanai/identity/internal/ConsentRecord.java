package com.poshanai.identity.internal;

import com.poshanai.identity.ConsentType;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "identity", name = "consent_record")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConsentRecord extends AssignedIdEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ConsentType type;

    @Column(name = "text_version", nullable = false, updatable = false)
    private String textVersion;

    @Column(name = "granted_at", nullable = false, updatable = false)
    private Instant grantedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    private ConsentRecord(UUID userId, ConsentType type, String textVersion, Instant grantedAt) {
        super(Ids.newId());
        this.userId = userId;
        this.type = type;
        this.textVersion = textVersion;
        this.grantedAt = grantedAt;
    }

    public void withdraw(Instant now) {
        this.withdrawnAt = now;
    }

    public static ConsentRecord granted(UUID userId, ConsentType type, String textVersion, Instant now) {
        return new ConsentRecord(userId, type, textVersion, now);
    }
}
