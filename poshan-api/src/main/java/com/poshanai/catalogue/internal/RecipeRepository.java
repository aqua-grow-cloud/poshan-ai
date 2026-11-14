package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.RecipeSummaryView;
import com.poshanai.catalogue.ReviewStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface RecipeRepository extends Repository<Recipe, UUID> {

    Recipe save(Recipe recipe);

    Optional<Recipe> findById(UUID id);

    List<Recipe> findAllByImportKeyIn(Collection<String> keys);

    @Query("""
            select new com.poshanai.catalogue.RecipeSummaryView(
                r.id, r.importKey, r.name, r.cuisine, r.status, r.servings, r.prepMinutes + r.cookMinutes)
            from Recipe r order by r.name
            """)
    List<RecipeSummaryView> summaries();

    @Query("""
            select new com.poshanai.catalogue.RecipeSummaryView(
                r.id, r.importKey, r.name, r.cuisine, r.status, r.servings, r.prepMinutes + r.cookMinutes)
            from Recipe r where r.status = :status order by r.name
            """)
    List<RecipeSummaryView> summariesWithStatus(@Param("status") ReviewStatus status);

    /**
     * Published recipes narrowed by name pattern, cuisine (empty means any) and total minutes. The diet filter
     * is applied by the service, on the few rows this returns.
     */
    @Query("""
            select r from Recipe r
            where r.status = com.poshanai.catalogue.ReviewStatus.PUBLISHED
              and lower(r.name) like :pattern escape '\\'
              and (:cuisine = '' or lower(r.cuisine) = :cuisine)
              and r.prepMinutes + r.cookMinutes <= :maxMinutes
            order by r.name
            """)
    List<Recipe> searchPublished(
            @Param("pattern") String pattern, @Param("cuisine") String cuisine, @Param("maxMinutes") int maxMinutes);

    List<Recipe> findAllByIdIn(Collection<UUID> ids);

    /** Every published recipe, by name: the pilot catalogue is small enough to filter in memory. */
    @Query("""
            select r from Recipe r
            where r.status = com.poshanai.catalogue.ReviewStatus.PUBLISHED
            order by r.name
            """)
    List<Recipe> findAllPublished();

    /** The cuisines of published recipes, each once, by name. */
    @Query("""
            select distinct r.cuisine from Recipe r
            where r.status = com.poshanai.catalogue.ReviewStatus.PUBLISHED
            order by r.cuisine
            """)
    List<String> publishedCuisines();

    /** True when some recipe in the given state uses the ingredient. */
    @Query("""
            select case when count(r) > 0 then true else false end
            from Recipe r join r.lines l
            where l.ingredientId = :ingredientId and r.status = :status
            """)
    boolean existsWithStatusUsingIngredient(
            @Param("status") ReviewStatus status, @Param("ingredientId") UUID ingredientId);
}
