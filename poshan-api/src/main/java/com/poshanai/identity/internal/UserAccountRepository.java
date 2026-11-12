package com.poshanai.identity.internal;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByKeycloakSubject(String keycloakSubject);

    @Modifying
    @Query(value = """
                    INSERT INTO identity.user_account
                        (id, keycloak_subject, email, display_name, status, is_platform_operator)
                    VALUES (:id, :subject, :email, :name, 'ACTIVE', :operator)
                    ON CONFLICT (keycloak_subject) DO NOTHING
                    """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("subject") String subject,
            @Param("email") String email,
            @Param("name") String name,
            @Param("operator") boolean operator);
}
