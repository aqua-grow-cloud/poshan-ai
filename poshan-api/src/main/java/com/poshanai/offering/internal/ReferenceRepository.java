package com.poshanai.offering.internal;

import com.poshanai.offering.ContentStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface ReferenceRepository extends Repository<Reference, UUID> {

    Reference save(Reference reference);

    Optional<Reference> findById(UUID id);

    List<Reference> findByOrganisationIdOrderByTitle(UUID organisationId);

    @Query("select r from Reference r where r.review.status = :status order by r.review.submittedAt, r.id")
    List<Reference> findWithStatus(@Param("status") ContentStatus status);
}
