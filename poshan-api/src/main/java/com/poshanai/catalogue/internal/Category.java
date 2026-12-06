package com.poshanai.catalogue.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One node of the category tree. A root has no parent. Categories are not reviewed: the operator edits them live. */
@Entity
@Table(schema = "catalogue", name = "category")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Category extends AssignedIdEntity {

    @Column(name = "import_key", updatable = false)
    private String importKey;

    @Column(nullable = false)
    private String name;

    @Column(name = "parent_id")
    private UUID parentId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    private Category(String importKey, String name, UUID parentId, Instant now) {
        super(Ids.newId());
        this.importKey = importKey;
        this.name = name;
        this.parentId = parentId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** @param importKey the key from an import file, or null for a category made by hand */
    public static Category create(String importKey, String name, UUID parentId, Instant now) {
        return new Category(importKey, name, parentId, now);
    }

    public void rename(String newName, Instant now) {
        this.name = newName;
        this.updatedAt = now;
    }

    public void moveUnder(UUID newParentId, Instant now) {
        this.parentId = newParentId;
        this.updatedAt = now;
    }
}
