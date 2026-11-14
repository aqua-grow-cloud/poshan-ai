package com.poshanai.mealplanning.internal;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface GenerationRunRepository extends Repository<GenerationRun, UUID> {

    GenerationRun save(GenerationRun generationRun);

    long countByOwnerUserIdAndCreatedAtGreaterThanEqual(UUID ownerUserId, Instant since);
}
