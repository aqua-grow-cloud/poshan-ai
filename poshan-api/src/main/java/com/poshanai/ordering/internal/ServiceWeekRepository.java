package com.poshanai.ordering.internal;

import com.poshanai.ordering.WeekStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ServiceWeekRepository extends Repository<ServiceWeek, UUID> {

    ServiceWeek save(ServiceWeek week);

    Optional<ServiceWeek> findById(UUID id);

    Optional<ServiceWeek> findBySubscriptionIdAndWeek(UUID subscriptionId, LocalDate week);

    List<ServiceWeek> findBySubscriptionIdOrderByWeek(UUID subscriptionId);

    List<ServiceWeek> findByUserIdAndWeek(UUID userId, LocalDate week);

    List<ServiceWeek> findByStatusOrderByWeek(WeekStatus status);

    void delete(ServiceWeek week);
}
