package com.poshanai.customer.internal;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface DietaryWishesRepository extends Repository<DietaryWishes, UUID> {

    DietaryWishes save(DietaryWishes wishes);

    Optional<DietaryWishes> findByUserId(UUID userId);
}
