package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.OfferStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface DeliveryOfferRepository extends Repository<DeliveryOffer, UUID> {

    DeliveryOffer save(DeliveryOffer offer);

    /** Without loading the offer: it is read only after its run is locked. */
    @Query("select o.runId from DeliveryOffer o where o.id = :id and o.courierId = :courierId")
    Optional<UUID> findRunId(@Param("id") UUID id, @Param("courierId") UUID courierId);

    Optional<DeliveryOffer> findById(UUID id);

    List<DeliveryOffer> findByRunIdOrderBySentAt(UUID runId);

    List<DeliveryOffer> findByCourierIdAndStatusOrderByRespondBy(UUID courierId, OfferStatus status);

    @Query("select distinct o.runId from DeliveryOffer o where o.status = com.poshanai.fulfilment.OfferStatus.OPEN"
            + " and o.respondBy <= :now")
    List<UUID> findRunsWithExpired(@Param("now") Instant now);
}
