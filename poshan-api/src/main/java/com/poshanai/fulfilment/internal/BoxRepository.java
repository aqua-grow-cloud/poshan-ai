package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.BoxStatus;
import com.poshanai.servicearea.DeliveryWindow;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface BoxRepository extends Repository<Box, UUID> {

    Box save(Box box);

    Optional<Box> findById(UUID id);

    List<Box> findByIdIn(Collection<UUID> ids);

    Optional<Box> findByCode(String code);

    Optional<Box> findByKitchenIdAndUserIdAndServiceDateAndWindowAndStatus(
            UUID kitchenId, UUID userId, LocalDate serviceDate, DeliveryWindow window, BoxStatus status);

    List<Box> findByKitchenIdAndServiceDateAndStatusNotOrderByWindowAscCodeAsc(
            UUID kitchenId, LocalDate serviceDate, BoxStatus status);

    List<Box> findByAreaIdAndWeekAndStatusIn(UUID areaId, LocalDate week, Collection<BoxStatus> statuses);

    List<Box> findByServiceDateLessThanEqualAndStatusIn(LocalDate serviceDate, Collection<BoxStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Box b where b.id in :ids order by b.id")
    List<Box> findAllForUpdate(@Param("ids") Collection<UUID> ids);
}
