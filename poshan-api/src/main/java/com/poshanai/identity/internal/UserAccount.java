package com.poshanai.identity.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "identity", name = "user_account")
public class UserAccount {

    @Id
    private UUID id;

    @Column(name = "keycloak_subject", nullable = false, updatable = false)
    private String keycloakSubject;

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

    @Version
    private Long version;

    protected UserAccount() {}

    public UUID getId() {
        return id;
    }

    public String getKeycloakSubject() {
        return keycloakSubject;
    }

    public String getEmail() {
        return email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isActive() {
        return "ACTIVE".equals(status);
    }

    /** Keycloak is the source of truth for name, email and the operator role. Returns true if anything changed. */
    public boolean syncFromIdentityProvider(String email, String displayName, boolean operator, Instant now) {
        boolean changed =
                !this.email.equals(email) || !this.displayName.equals(displayName) || this.platformOperator != operator;
        if (changed) {
            this.email = email;
            this.displayName = displayName;
            this.platformOperator = operator;
            this.updatedAt = now;
        }
        return changed;
    }
}
