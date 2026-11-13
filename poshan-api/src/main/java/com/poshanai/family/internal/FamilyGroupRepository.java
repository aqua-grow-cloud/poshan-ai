package com.poshanai.family.internal;

import com.poshanai.family.FamilySummaryView;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface FamilyGroupRepository extends Repository<FamilyGroup, UUID> {

    FamilyGroup save(FamilyGroup familyGroup);

    Optional<FamilyGroup> findById(UUID id);

    /** Serialises changes that must look at all members of one family (for example the last-admin rule). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FamilyGroup f where f.id = :id")
    Optional<FamilyGroup> findByIdForUpdate(@Param("id") UUID id);

    /** The operator's overview: counts come from sub-selects, so the list is one query. */
    @Query("""
            select new com.poshanai.family.FamilySummaryView(
                f.id, f.name, f.createdAt,
                (select count(m) from FamilyMembership m
                    where m.familyGroupId = f.id and m.status = :active),
                (select count(i) from FamilyInvitation i
                    where i.familyGroupId = f.id and i.status = :pending and i.expiresAt > :now))
            from FamilyGroup f
            order by f.createdAt desc
            """)
    List<FamilySummaryView> summaries(
            @Param("active") MembershipStatus active,
            @Param("pending") InvitationStatus pending,
            @Param("now") Instant now);
}
