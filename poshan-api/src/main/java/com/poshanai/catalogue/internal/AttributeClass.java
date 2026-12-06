package com.poshanai.catalogue.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

/** A named group of attributes, attached to categories. Not reviewed: the operator edits it live. */
@Entity
@Table(schema = "catalogue", name = "attribute_class")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AttributeClass extends AssignedIdEntity {

    @Column(nullable = false)
    private String name;

    @ElementCollection
    @CollectionTable(
            schema = "catalogue",
            name = "attribute_class_category",
            joinColumns = @JoinColumn(name = "class_id"))
    @Column(name = "category_id", nullable = false)
    @BatchSize(size = 50)
    private Set<UUID> categoryIds = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    private AttributeClass(String name, Set<UUID> categoryIds, Instant now) {
        super(Ids.newId());
        this.name = name;
        this.categoryIds.addAll(categoryIds);
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static AttributeClass create(String name, Set<UUID> categoryIds, Instant now) {
        return new AttributeClass(name, categoryIds, now);
    }

    public void change(String newName, Set<UUID> newCategoryIds, Instant now) {
        this.name = newName;
        this.categoryIds.clear();
        this.categoryIds.addAll(newCategoryIds);
        this.updatedAt = now;
    }
}
