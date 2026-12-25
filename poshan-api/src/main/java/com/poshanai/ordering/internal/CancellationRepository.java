package com.poshanai.ordering.internal;

import com.poshanai.ordering.CancellationStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface CancellationRepository extends Repository<Cancellation, UUID> {

    Cancellation save(Cancellation cancellation);

    Optional<Cancellation> findById(UUID id);

    List<Cancellation> findByStatusOrderByReceivedAt(CancellationStatus status);
}
