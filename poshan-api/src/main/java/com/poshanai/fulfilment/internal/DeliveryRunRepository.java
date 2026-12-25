package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.RunStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface DeliveryRunRepository extends Repository<DeliveryRun, UUID> {

    DeliveryRun save(DeliveryRun run);

    void flush();

    Optional<DeliveryRun> findById(UUID id);

    Optional<DeliveryRun> findByCodeAndKitchenId(String code, UUID kitchenId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from DeliveryRun r where r.id in :ids order by r.id")
    List<DeliveryRun> findAllForUpdate(@Param("ids") Collection<UUID> ids);

    List<DeliveryRun> findByAreaIdAndWeekOrderByPickupAtAscIdAsc(UUID areaId, LocalDate week);

    List<DeliveryRun> findByStatusIn(Collection<RunStatus> statuses);

    List<DeliveryRun> findByCourierIdAndPickupAtAfterOrderByPickupAtAscIdAsc(UUID courierId, Instant after);

    List<DeliveryRun> findByDriverIdAndStatusIn(UUID driverId, Collection<RunStatus> statuses);

    int countByCourierIdAndWeek(UUID courierId, LocalDate week);
}
