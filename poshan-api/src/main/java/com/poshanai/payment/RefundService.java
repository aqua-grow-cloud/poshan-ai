package com.poshanai.payment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.payment.internal.Charge;
import com.poshanai.payment.internal.ChargeRepository;
import com.poshanai.payment.internal.Refund;
import com.poshanai.payment.internal.RefundRepository;
import com.poshanai.payment.internal.RefundSteps;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.ExternalServiceException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Gives money back to the card it came from, at most once per reference and never more than was paid. */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class RefundService {

    private final RefundRepository refundRepository;
    private final ChargeRepository chargeRepository;
    private final RefundSteps refundSteps;
    private final PaymentProvider paymentProvider;
    private final StaffAccessService staffAccessService;
    private final AuditService auditService;
    private final Clock clock;

    /** The platform failed, so the money goes back without anybody asking (BR-38). Repeating it does nothing. */
    @Transactional
    public void giveBack(UUID chargeId, UUID reference, String reason, List<MoneyLine> lines) {
        create(chargeId, reference, reason, lines, null, false);
    }

    /** @param needsApproval whether a second person has to agree first */
    @Transactional
    public void giveBackByStaff(
            UUID chargeId, UUID reference, String reason, List<MoneyLine> lines, UUID staffId, boolean needsApproval) {
        if (!create(chargeId, reference, reason, lines, staffId, needsApproval)) {
            throw new BusinessRuleViolationException("This has already been refunded.");
        }
    }

    @Transactional(readOnly = true)
    public List<RefundView> awaitingApproval(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        return refundRepository.findTop100ByStatusOrderByCreatedAt(RefundStatus.AWAITING_APPROVAL).stream()
                .map(refund -> new RefundView(
                        refund.getId(),
                        refund.getStatus(),
                        chargeRepository
                                .findById(refund.getChargeId())
                                .orElseThrow()
                                .getMarket(),
                        refund.getAmountCents(),
                        refund.getReason(),
                        refund.getRequestedBy(),
                        refund.getCreatedAt()))
                .toList();
    }

    @Transactional
    public void decide(AccountView caller, UUID refundId, boolean approve) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        Refund refund = refundRepository
                .findByIdForUpdate(refundId)
                .orElseThrow(() -> new ResourceNotFoundException("This refund does not exist."));
        refund.decide(approve, caller.id());
        if (!approve) {
            chargeRepository
                    .findByIdForUpdate(refund.getChargeId())
                    .orElseThrow()
                    .releaseRefund(refund.getAmountCents());
        }
        auditService.record(
                AuditAction.REFUND_DECIDED,
                caller.id(),
                refund.getUserId(),
                "refund",
                refundId,
                Map.of("approved", String.valueOf(approve)));
    }

    /** Sends what is due to the provider. One that fails stays due and does not hold up the others. */
    @Transactional(propagation = Propagation.NEVER)
    public void payOut() {
        for (Refund refund : refundRepository.findTop100ByStatusOrderByCreatedAt(RefundStatus.PENDING)) {
            try {
                String chargeKey = chargeRepository
                        .findById(refund.getChargeId())
                        .orElseThrow()
                        .key();
                paymentProvider.refund(refund.getId().toString(), chargeKey, refund.getAmountCents());
                refundSteps.done(refund.getId());
            } catch (ExternalServiceException unreachable) {
                log.warn("The payment provider did not answer for refund {}", refund.getId());
            }
        }
    }

    private boolean create(
            UUID chargeId, UUID reference, String reason, List<MoneyLine> lines, UUID staffId, boolean needsApproval) {
        // The lock on the charge comes first, so that two refunds for the same reference are seen one after the other.
        Charge charge = chargeRepository.findByIdForUpdate(chargeId).orElseThrow();
        if (charge.getStatus() != ChargeStatus.SUCCEEDED
                || refundRepository.existsByReferenceAndStatusNot(reference, RefundStatus.REFUSED)) {
            return false;
        }
        List<MoneyLine> granted = charge.reserveRefund(lines);
        if (granted.isEmpty()) {
            return false;
        }
        Refund refund = refundRepository.save(
                new Refund(charge, reference, granted, reason, staffId, needsApproval, clock.instant()));
        auditService.record(
                AuditAction.REFUND_CREATED,
                staffId,
                charge.getUserId(),
                "refund",
                refund.getId(),
                Map.of(
                        "amountCents",
                        String.valueOf(refund.getAmountCents()),
                        "needsApproval",
                        String.valueOf(needsApproval)));
        return true;
    }
}
