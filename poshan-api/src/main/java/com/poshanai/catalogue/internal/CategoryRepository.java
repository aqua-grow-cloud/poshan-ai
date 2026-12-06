package com.poshanai.catalogue.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface CategoryRepository extends Repository<Category, UUID> {

    Category save(Category category);

    void delete(Category category);

    Optional<Category> findById(UUID id);

    /** The whole tree: the pilot has a few dozen categories, so it is always read whole. */
    List<Category> findAllByOrderByNameAsc();

    List<Category> findAllByIdIn(Collection<UUID> ids);

    List<Category> findAllByImportKeyIn(Collection<String> keys);

    boolean existsByParentId(UUID parentId);
}
