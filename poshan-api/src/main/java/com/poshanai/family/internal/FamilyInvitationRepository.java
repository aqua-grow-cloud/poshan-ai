package com.poshanai.family.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface FamilyInvitationRepository extends Repository<FamilyInvitation, UUID> {

    FamilyInvitation save(FamilyInvitation invitation);

    List<FamilyInvitation> findByFamilyGroupIdOrderByCreatedAtDesc(UUID familyGroupId);

    Optional<FamilyInvitation> findByIdAndFamilyGroupId(UUID id, UUID familyGroupId);
}
