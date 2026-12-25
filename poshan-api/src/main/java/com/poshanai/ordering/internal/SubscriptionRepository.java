package com.poshanai.ordering.internal;

import com.poshanai.ordering.SubscriptionStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface SubscriptionRepository extends Repository<Subscription, UUID> {

    Subscription save(Subscription subscription);

    Optional<Subscription> findById(UUID id);

    /** Every change of a subscription or its weeks takes this lock first, so that they happen one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Subscription s where s.id = :id")
    Optional<Subscription> findByIdForUpdate(@Param("id") UUID id);

    /** The same lock, for work that starts from a week. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Subscription s where s.id ="
            + " (select w.subscriptionId from ServiceWeek w where w.id = :weekId)")
    Optional<Subscription> lockByWeek(@Param("weekId") UUID weekId);

    List<Subscription> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<Subscription> findByContractNo(String contractNo);

    boolean existsByUserIdAndStatusNot(UUID userId, SubscriptionStatus status);

    @Query("select s.id from Subscription s where s.status in :statuses order by s.createdAt")
    List<UUID> findIdsWithStatus(@Param("statuses") Collection<SubscriptionStatus> statuses);

    @Query("select s.id from Subscription s where s.status ="
            + " com.poshanai.ordering.SubscriptionStatus.PENDING_PAYMENT and s.expiresAt < :now")
    List<UUID> findExpiredCheckouts(@Param("now") Instant now);

    @Query("select s.id from Subscription s where s.planId = :planId"
            + " and s.status <> com.poshanai.ordering.SubscriptionStatus.ENDED")
    List<UUID> findIdsOfPlan(@Param("planId") UUID planId);
}
