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

    /** Any recipe by id, adapted ones included. Only for code that has already decided who may see it. */
    Optional<Recipe> findById(UUID id);

    /** A knowledge-base recipe by id: what the operator reviews. An adapted recipe is never found this way. */
    @Query("select r from Recipe r where r.id = :id and r.origin = com.poshanai.catalogue.RecipeOrigin.KNOWLEDGE_BASE")
    Optional<Recipe> findKnowledgeBaseById(@Param("id") UUID id);

    /** The adapted recipes of one person, by name. */
    @Query("""
            select r from Recipe r
            where r.origin = com.poshanai.catalogue.RecipeOrigin.AI_ADAPTED and r.ownerUserId = :ownerUserId
            order by r.name
            """)
    List<Recipe> findAdaptedOwnedBy(@Param("ownerUserId") UUID ownerUserId);

    /** One adapted recipe, only if it belongs to the given person. */
    @Query("""
            select r from Recipe r
            where r.id = :id and r.origin = com.poshanai.catalogue.RecipeOrigin.AI_ADAPTED
              and r.ownerUserId = :ownerUserId
            """)
    Optional<Recipe> findAdaptedByIdAndOwner(@Param("id") UUID id, @Param("ownerUserId") UUID ownerUserId);

    void delete(Recipe recipe);

    List<Recipe> findAllByImportKeyIn(Collection<String> keys);

    @Query("""
            select new com.poshanai.catalogue.RecipeSummaryView(
                r.id, r.importKey, r.name, r.kind, r.cuisine, r.status, r.servings, r.prepMinutes + r.cookMinutes)
            from Recipe r where r.origin = com.poshanai.catalogue.RecipeOrigin.KNOWLEDGE_BASE order by r.name
            """)
    List<RecipeSummaryView> summaries();

    @Query("""
            select new com.poshanai.catalogue.RecipeSummaryView(
                r.id, r.importKey, r.name, r.kind, r.cuisine, r.status, r.servings, r.prepMinutes + r.cookMinutes)
            from Recipe r where r.status = :status and r.origin = com.poshanai.catalogue.RecipeOrigin.KNOWLEDGE_BASE order by r.name
            """)
    List<RecipeSummaryView> summariesWithStatus(@Param("status") ReviewStatus status);

    /**
     * Published recipes narrowed by name pattern, cuisine (empty means any) and total minutes. The diet filter
     * is applied by the service, on the few rows this returns.
     */
    @Query("""
            select r from Recipe r
            where r.status = com.poshanai.catalogue.ReviewStatus.PUBLISHED
              and r.origin = com.poshanai.catalogue.RecipeOrigin.KNOWLEDGE_BASE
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
              and r.origin = com.poshanai.catalogue.RecipeOrigin.KNOWLEDGE_BASE
            order by r.name
            """)
    List<Recipe> findAllPublished();

    /** Every catalogue recipe in any state, for counting what sits in each category. */
    @Query("select r from Recipe r where r.origin = com.poshanai.catalogue.RecipeOrigin.KNOWLEDGE_BASE")
    List<Recipe> findAllKnowledgeBase();

    /** True when some recipe sits in the category. */
    @Query(
            "select case when count(r) > 0 then true else false end from Recipe r join r.categoryIds c where c = :categoryId")
    boolean existsInCategory(@Param("categoryId") UUID categoryId);

    /** True when some recipe carries the option. */
    @Query(
            "select case when count(r) > 0 then true else false end from Recipe r join r.attributeOptionIds o where o = :optionId")
    boolean existsWithOption(@Param("optionId") UUID optionId);

    /** The cuisines of published recipes, each once, by name. */
    @Query("""
            select distinct r.cuisine from Recipe r
            where r.status = com.poshanai.catalogue.ReviewStatus.PUBLISHED
              and r.origin = com.poshanai.catalogue.RecipeOrigin.KNOWLEDGE_BASE
            order by r.cuisine
            """)
    List<String> publishedCuisines();

    /** True when some recipe in the given state uses the ingredient. */
    @Query("""
            select case when count(r) > 0 then true else false end
            from Recipe r join r.lines l
            where l.ingredientId = :ingredientId and r.status = :status and r.origin = com.poshanai.catalogue.RecipeOrigin.KNOWLEDGE_BASE
            """)
    boolean existsWithStatusUsingIngredient(
            @Param("status") ReviewStatus status, @Param("ingredientId") UUID ingredientId);
}
