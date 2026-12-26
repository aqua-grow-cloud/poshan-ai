package com.poshanai.partner.internal;

import com.poshanai.partner.MyOrganisationView;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface OrganisationRepository extends Repository<Organisation, UUID> {

    Organisation save(Organisation organisation);

    Optional<Organisation> findById(UUID id);

    /** Every organisation: for the platform operator only. */
    List<Organisation> findAllByOrderByCreatedAtDesc();

    /** Serialises changes that must look at all members of one organisation (the last-owner rule). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Organisation o where o.id = :id")
    Optional<Organisation> findByIdForUpdate(@Param("id") UUID id);

    /** The organisations one person works for: how a caller's tenants are resolved, from their own user id. */
    @Query("""
            select new com.poshanai.partner.MyOrganisationView(
                o.id, o.market, o.type, o.name, m.role,
                case when m.role = com.poshanai.partner.OrganisationRole.OWNER or m.mayAcceptWork = true
                    then true else false end,
                case when m.hygieneConfirmedAt is not null then true else false end)
            from Organisation o join OrganisationMembership m on m.organisationId = o.id
            where m.userId = :userId and m.status = :active
            order by o.name, o.id
            """)
    List<MyOrganisationView> findByMember(
            @Param("userId") UUID userId, @Param("active") OrganisationMembershipStatus active);
}
