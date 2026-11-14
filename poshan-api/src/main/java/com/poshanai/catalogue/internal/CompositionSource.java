package com.poshanai.catalogue.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A published table of food composition, for example USDA FoodData Central in a given release. */
@Entity
@Table(schema = "catalogue", name = "composition_source")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CompositionSource extends AssignedIdEntity {

    @Column(nullable = false, updatable = false)
    private String name;

    @Column(nullable = false, updatable = false)
    private String version;

    @Column(nullable = false, updatable = false)
    private String licence;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private CompositionSource(String name, String version, String licence, Instant now) {
        super(Ids.newId());
        this.name = name;
        this.version = version;
        this.licence = licence;
        this.createdAt = now;
    }

    public static CompositionSource registered(String name, String version, String licence, Instant now) {
        return new CompositionSource(name, version, licence == null ? "" : licence, now);
    }
}
