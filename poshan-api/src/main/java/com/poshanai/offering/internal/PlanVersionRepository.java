package com.poshanai.offering.internal;

import com.poshanai.offering.ContentStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PlanVersionRepository extends Repository<PlanVersion, UUID> {

    PlanVersion save(PlanVersion version);

    /** Writes at once, so that the answer carries the new edit version. */
    PlanVersion saveAndFlush(PlanVersion version);

    Optional<PlanVersion> findById(UUID id);

    List<PlanVersion> findByOrganisationIdOrderByNameAscVersionNoDesc(UUID organisationId);

    List<PlanVersion> findByPlanIdOrderByVersionNoDesc(UUID planId);

    @Query("select v from PlanVersion v where v.review.status = :status order by v.review.submittedAt, v.id")
    List<PlanVersion> findWithStatus(@Param("status") ContentStatus status);

    @Query("select v from PlanVersion v where v.planId = :planId"
            + " and v.review.status = com.poshanai.offering.ContentStatus.PUBLISHED")
    Optional<PlanVersion> findPublished(@Param("planId") UUID planId);

    /** Versions that are or will be served and contain one of these meals. */
    @Query("select distinct v from PlanVersion v join v.slots s where s.mealId in :mealIds"
            + " and v.review.status in (com.poshanai.offering.ContentStatus.PUBLISHED,"
            + " com.poshanai.offering.ContentStatus.SUPERSEDED)")
    List<PlanVersion> findReleasedWithMeals(@Param("mealIds") Collection<UUID> mealIds);
}
