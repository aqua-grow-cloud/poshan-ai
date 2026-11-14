package com.poshanai.profile.internal;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Every method names the owner: there is no way to ask for "a" profile. */
public interface FoodProfileRepository extends Repository<FoodProfile, UUID> {

    FoodProfile save(FoodProfile foodProfile);

    Optional<FoodProfile> findByUserId(UUID userId);
}
