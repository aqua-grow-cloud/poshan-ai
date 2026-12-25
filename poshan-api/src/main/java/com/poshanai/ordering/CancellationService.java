package com.poshanai.ordering;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.identity.UserAccountService;
import com.poshanai.ordering.internal.Cancellation;
import com.poshanai.ordering.internal.CancellationRepository;
import com.poshanai.ordering.internal.Subscription;
import com.poshanai.ordering.internal.SubscriptionChanges;
import com.poshanai.ordering.internal.SubscriptionRepository;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "Cancel contracts here": works without signing in, and the moment of arrival always counts. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class CancellationService {

    private final CancellationRepository cancellationRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionChanges subscriptionChanges;
    private final UserAccountService userAccountService;
    private final StaffAccessService staffAccessService;
    private final AuditService auditService;
    private final Clock clock;

    /** The answer never says what did not match, so that nobody can try out contract numbers. */
    @Transactional
    public CancellationReceipt receive(String name, String email, String contractNo) {
        Cancellation cancellation = cancellationRepository.save(new Cancellation(
                name.strip(), email.strip(), contractNo.strip().toUpperCase(Locale.ROOT), clock.instant()));
        subscriptionRepository
                .findByContractNo(cancellation.getContractNo())
                .filter(subscription ->
                        canBeCancelled(subscription) && belongsTo(subscription, cancellation.getEmail()))
                .ifPresent(subscription -> apply(cancellation, subscription.getId(), null));
        return toView(cancellation);
    }

    @Transactional(readOnly = true)
    public CancellationReceipt receipt(UUID id) {
        return toView(find(id));
    }

    @Transactional(readOnly = true)
    public List<OpenCancellation> open(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.SUPPORT);
        return cancellationRepository.findByStatusOrderByReceivedAt(CancellationStatus.IN_CHECK).stream()
                .map(cancellation -> new OpenCancellation(
                        cancellation.getId(),
                        cancellation.getName(),
                        cancellation.getEmail(),
                        cancellation.getContractNo(),
                        cancellation.getReceivedAt()))
                .toList();
    }

    /** @param contractNo the contract that was meant, or null when there is none */
    @Transactional
    public CancellationReceipt decide(AccountView caller, UUID id, String contractNo) {
        staffAccessService.require(caller, StaffPermission.SUPPORT);
        Cancellation cancellation = find(id);
        if (contractNo == null) {
            cancellation.refuse(caller.id());
        } else {
            Subscription subscription = subscriptionRepository
                    .findByContractNo(contractNo.strip().toUpperCase(Locale.ROOT))
                    .orElseThrow(() -> new ResourceNotFoundException("This contract does not exist."));
            apply(cancellation, subscription.getId(), caller.id());
        }
        auditService.record(
                AuditAction.CANCELLATION_DECIDED,
                caller.id(),
                null,
                "cancellation",
                id,
                Map.of("status", cancellation.getStatus().name()));
        return toView(cancellation);
    }

    private void apply(Cancellation cancellation, UUID subscriptionId, UUID by) {
        cancellation.applyTo(
                subscriptionChanges.cancel(subscriptionId, cancellation.getReceivedAt(), EndCause.CUSTOMER), by);
    }

    private static boolean canBeCancelled(Subscription subscription) {
        return subscription.getStatus() != SubscriptionStatus.ENDED
                && subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT;
    }

    private boolean belongsTo(Subscription subscription, String email) {
        return userAccountService
                .findActive(subscription.getUserId())
                .filter(account -> account.email().equalsIgnoreCase(email))
                .isPresent();
    }

    private Cancellation find(UUID id) {
        return cancellationRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("This cancellation does not exist."));
    }

    private static CancellationReceipt toView(Cancellation cancellation) {
        return new CancellationReceipt(
                cancellation.getId(),
                cancellation.getName(),
                cancellation.getContractNo(),
                cancellation.getReceivedAt(),
                cancellation.getStatus(),
                cancellation.getEndWeek());
    }
}
