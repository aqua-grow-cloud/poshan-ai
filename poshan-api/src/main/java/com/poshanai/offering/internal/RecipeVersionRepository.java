package com.poshanai.offering.internal;

import com.poshanai.offering.ContentStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface RecipeVersionRepository extends Repository<RecipeVersion, UUID> {

    RecipeVersion save(RecipeVersion version);

    /** Writes at once, so that the answer carries the new edit version. */
    RecipeVersion saveAndFlush(RecipeVersion version);

    Optional<RecipeVersion> findById(UUID id);

    List<RecipeVersion> findByOrganisationIdOrderByNameAscVersionNoDesc(UUID organisationId);

    List<RecipeVersion> findByRecipeIdOrderByVersionNoDesc(UUID recipeId);

    @Query("select v from RecipeVersion v where v.review.status = :status order by v.review.submittedAt, v.id")
    List<RecipeVersion> findWithStatus(@Param("status") ContentStatus status);

    @Query("select v from RecipeVersion v where v.recipeId = :recipeId"
            + " and v.review.status = com.poshanai.offering.ContentStatus.PUBLISHED")
    Optional<RecipeVersion> findPublished(@Param("recipeId") UUID recipeId);

    @Query("select v from RecipeVersion v where v.review.status = com.poshanai.offering.ContentStatus.PUBLISHED"
            + " and v.licenceUntil between :from and :to and v.licenceUnlimited = false and v.licenceWarned = false")
    List<RecipeVersion> findPublishedWithLicenceEnding(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
