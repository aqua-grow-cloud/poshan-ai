package com.poshanai.family.internal;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface FamilyInvitationRepository extends Repository<FamilyInvitation, UUID> {

    FamilyInvitation save(FamilyInvitation invitation);

    List<FamilyInvitation> findByFamilyGroupIdOrderByCreatedAtDesc(UUID familyGroupId);

    Optional<FamilyInvitation> findByIdAndFamilyGroupId(UUID id, UUID familyGroupId);

    /** For the public join page: the secret is the only way in, and only its hash is ever compared. */
    Optional<FamilyInvitation> findByTokenHash(String tokenHash);

    /** Used when a link is consumed, so two people using the same link at once cannot both succeed. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from FamilyInvitation i where i.tokenHash = :tokenHash")
    Optional<FamilyInvitation> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);
}
