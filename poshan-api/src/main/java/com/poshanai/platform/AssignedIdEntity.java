package com.poshanai.platform;

import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import java.util.UUID;
import lombok.Getter;
import org.springframework.data.domain.Persistable;

/**
 * Base class for entities whose id the application assigns (see {@link Ids}). Tells Spring Data that a
 * freshly constructed instance is new, so {@code save()} inserts directly instead of selecting first.
 */
@MappedSuperclass
public abstract class AssignedIdEntity implements Persistable<UUID> {

    @Id
    @Getter
    private UUID id;

    @Transient
    private boolean fresh = true;

    protected AssignedIdEntity() {}

    protected AssignedIdEntity(UUID id) {
        this.id = id;
    }

    /** For a copy that is made through the empty constructor. */
    protected final void assignId(UUID id) {
        this.id = id;
    }

    @Override
    public boolean isNew() {
        return fresh;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        fresh = false;
    }
}
