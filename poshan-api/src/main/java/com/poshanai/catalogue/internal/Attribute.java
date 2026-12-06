package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.AttributeKind;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One thing a recipe is described by within a class, such as Fibre. Its kind never changes once made. */
@Entity
@Table(schema = "catalogue", name = "attribute")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Attribute extends AssignedIdEntity {

    @Column(name = "class_id", nullable = false, updatable = false)
    private UUID classId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private AttributeKind kind;

    @Column(nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    private Attribute(UUID classId, String name, AttributeKind kind, int position, Instant now) {
        super(Ids.newId());
        this.classId = classId;
        this.name = name;
        this.kind = kind;
        this.position = position;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Attribute create(UUID classId, String name, AttributeKind kind, int position, Instant now) {
        return new Attribute(classId, name, kind, position, now);
    }

    public void rename(String newName, Instant now) {
        this.name = newName;
        this.updatedAt = now;
    }
}
