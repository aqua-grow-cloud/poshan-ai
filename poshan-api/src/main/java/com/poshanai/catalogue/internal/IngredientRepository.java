package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.IngredientSummaryView;
import com.poshanai.catalogue.ReviewStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface IngredientRepository extends Repository<Ingredient, UUID> {

    Ingredient save(Ingredient ingredient);

    Optional<Ingredient> findById(UUID id);

    List<Ingredient> findAllByIdIn(Collection<UUID> ids);

    List<Ingredient> findAllByImportKeyIn(Collection<String> keys);

    /** Used to find a different ingredient that already has the name an import wants (names are unique). */
    @Query("select i from Ingredient i where lower(i.name) in :lowerCaseNames")
    List<Ingredient> findAllByLowerCaseNameIn(@Param("lowerCaseNames") Collection<String> lowerCaseNames);

    /** Every published ingredient, by name: the pilot catalogue is small. */
    @Query("""
            select i from Ingredient i
            where i.status = com.poshanai.catalogue.ReviewStatus.PUBLISHED
            order by i.name
            """)
    List<Ingredient> findAllPublished();

    /** Published ingredients whose name contains the pattern (lower case, already escaped), by name. */
    @Query("""
            select i from Ingredient i
            where i.status = com.poshanai.catalogue.ReviewStatus.PUBLISHED
              and lower(i.name) like :pattern escape '\\'
            order by i.name
            """)
    List<Ingredient> searchPublished(@Param("pattern") String pattern);

    @Query("""
            select new com.poshanai.catalogue.IngredientSummaryView(i.id, i.importKey, i.name, i.status, i.dietClass)
            from Ingredient i order by i.name
            """)
    List<IngredientSummaryView> summaries();

    @Query("""
            select new com.poshanai.catalogue.IngredientSummaryView(i.id, i.importKey, i.name, i.status, i.dietClass)
            from Ingredient i where i.status = :status order by i.name
            """)
    List<IngredientSummaryView> summariesWithStatus(@Param("status") ReviewStatus status);
}
