package com.poshanai.fulfilment.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface DeliveryRepository extends Repository<Delivery, UUID> {

    Delivery save(Delivery delivery);

    Optional<Delivery> findById(UUID id);

    List<Delivery> findByRunIdOrderByStopNo(UUID runId);

    List<Delivery> findByBoxIdIn(Collection<UUID> boxIds);
}
