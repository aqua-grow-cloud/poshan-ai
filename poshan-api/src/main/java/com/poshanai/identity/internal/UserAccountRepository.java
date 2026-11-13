package com.poshanai.identity.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByExternalSubject(String externalSubject);

    /**
     * Native SQL because JPA has no atomic insert-if-absent: two simultaneous first requests must not create
     * two accounts, and a unique violation inside a JPA transaction would poison it. Id and times come from
     * the caller ({@code Ids}, {@code Clock}), never from database defaults.
     */
    @Modifying
    @Query(value = """
                    INSERT INTO identity.user_account
                        (id, external_subject, email, display_name, status, is_platform_operator,
                         created_at, updated_at, version)
                    VALUES (:id, :subject, :email, :name, 'ACTIVE', :operator, :now, :now, 0)
                    ON CONFLICT (external_subject) DO NOTHING
                    """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("subject") String subject,
            @Param("email") String email,
            @Param("name") String name,
            @Param("operator") boolean operator,
            @Param("now") Instant now);
}
