package com.poshanai.customer.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface DeliveryAddressRepository extends Repository<DeliveryAddress, UUID> {

    DeliveryAddress save(DeliveryAddress address);

    Optional<DeliveryAddress> findByUserIdAndValidFromWeek(UUID userId, LocalDate week);

    Optional<DeliveryAddress> findFirstByUserIdAndValidFromWeekLessThanEqualOrderByValidFromWeekDesc(
            UUID userId, LocalDate week);

    List<DeliveryAddress> findByUserIdOrderByValidFromWeek(UUID userId);
}
