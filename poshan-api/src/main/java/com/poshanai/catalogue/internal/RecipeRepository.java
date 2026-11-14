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

    /** True when some recipe in the given state uses the ingredient. */
    @Query("""
            select case when count(r) > 0 then true else false end
            from Recipe r join r.lines l
            where l.ingredientId = :ingredientId and r.status = :status
            """)
    boolean existsWithStatusUsingIngredient(
            @Param("status") ReviewStatus status, @Param("ingredientId") UUID ingredientId);
}
