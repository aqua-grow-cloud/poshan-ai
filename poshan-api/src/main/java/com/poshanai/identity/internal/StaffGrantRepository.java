package com.poshanai.identity.internal;

import com.poshanai.identity.StaffPermission;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface StaffGrantRepository extends Repository<StaffGrant, UUID> {

    StaffGrant save(StaffGrant grant);

    void delete(StaffGrant grant);

    boolean existsByUserIdAndPermission(UUID userId, StaffPermission permission);

    Optional<StaffGrant> findByUserIdAndPermission(UUID userId, StaffPermission permission);

    /** Everybody's: for the platform operator only. */
    List<StaffGrant> findAll();

    List<StaffGrant> findByUserId(UUID userId);

    List<StaffGrant> findByPermission(StaffPermission permission);
}
