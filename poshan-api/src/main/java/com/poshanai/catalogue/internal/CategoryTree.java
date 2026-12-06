package com.poshanai.catalogue.internal;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The category tree in memory: who is below whom. Pure; built from the rows of the whole tree. */
public final class CategoryTree {

    private final Map<UUID, UUID> parentOf = new HashMap<>();
    private final Map<UUID, Set<UUID>> childrenOf = new HashMap<>();

    public CategoryTree(List<Category> categories) {
        for (Category category : categories) {
            parentOf.put(category.getId(), category.getParentId());
            if (category.getParentId() != null) {
                childrenOf
                        .computeIfAbsent(category.getParentId(), parent -> new HashSet<>())
                        .add(category.getId());
            }
        }
    }

    public boolean contains(UUID categoryId) {
        return parentOf.containsKey(categoryId);
    }

    /** The category and everything below it. */
    public Set<UUID> subtreeOf(UUID categoryId) {
        Set<UUID> result = new HashSet<>();
        ArrayDeque<UUID> pending = new ArrayDeque<>();
        pending.add(categoryId);
        while (!pending.isEmpty()) {
            UUID current = pending.poll();
            if (result.add(current)) {
                pending.addAll(childrenOf.getOrDefault(current, Set.of()));
            }
        }
        return result;
    }

    /** The category and every ancestor up to its root. */
    public Set<UUID> pathTo(UUID categoryId) {
        Set<UUID> result = new HashSet<>();
        UUID current = categoryId;
        while (current != null && result.add(current)) {
            current = parentOf.get(current);
        }
        return result;
    }
}
