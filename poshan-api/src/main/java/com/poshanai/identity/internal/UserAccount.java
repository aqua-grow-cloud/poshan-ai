package com.poshanai.identity.internal;

import com.poshanai.platform.OperationNotAllowedException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "identity", name = "user_account")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserAccount {

    private static final String ACTIVE = "ACTIVE";

    @Id
    private UUID id;

    @Column(name = "login_id", nullable = false, updatable = false)
    private String loginId;

    @Column(nullable = false)
    private String email;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(nullable = false)
    private String status;

    @Column(name = "is_platform_operator", nullable = false)
    private boolean platformOperator;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** When this person proved they control the email address; null in the pilot, which sends no mail. */
    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Version
    private Long version;

    /** Keycloak is the source of truth for name, email and the operator role. Unchanged data writes nothing. */
    public void syncFromIdentityProvider(String email, String displayName, boolean operator, Instant now) {
        boolean unchanged =
                this.email.equals(email) && this.displayName.equals(displayName) && this.platformOperator == operator;
        if (unchanged) {
            return;
        }
        if (!this.email.equalsIgnoreCase(email)) {
            this.emailVerifiedAt = null;
        }
        this.email = email;
        this.displayName = displayName;
        this.platformOperator = operator;
        this.updatedAt = now;
    }

    public void changeDisplayName(String newDisplayName, Instant now) {
        this.displayName = newDisplayName;
        this.updatedAt = now;
    }

    public void verifyEmail(Instant now) {
        if (emailVerifiedAt == null) {
            this.emailVerifiedAt = now;
            this.updatedAt = now;
        }
    }

    public boolean isActive() {
        return ACTIVE.equals(status);
    }

    public void ensureActive() {
        if (!isActive()) {
            throw new OperationNotAllowedException("Your account is disabled.");
        }
    }
}
