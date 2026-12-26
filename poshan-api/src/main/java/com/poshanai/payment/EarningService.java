package com.poshanai.payment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.partner.OrganisationAccessService;
import com.poshanai.partner.OrganisationMarketService;
import com.poshanai.partner.OrganisationNames;
import com.poshanai.payment.internal.Earning;
import com.poshanai.payment.internal.EarningRepository;
import com.poshanai.payment.internal.StatementRepository;
import com.poshanai.platform.Ids;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.OperationNotAllowedException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What partners have earned, line by line. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class EarningService {

    private final EarningRepository earningRepository;
    private final StatementRepository statementRepository;
    private final OrganisationAccessService organisationAccessService;
    private final OrganisationNames organisationNames;
    private final OrganisationMarketService organisationMarketService;
    private final StaffAccessService staffAccessService;
    private final AuditService auditService;
    private final Clock clock;

    /** Called by the modules in which the work was done; they have checked that it is finished. */
    @Transactional
    public void earn(NewEarning work) {
        if (earningRepository.existsByOrganisationIdAndKindAndWorkId(
                work.organisationId(), work.kind(), work.workId())) {
            return;
        }
        earningRepository.save(new Earning(
                work.organisationId(),
                work.kind(),
                work.workId(),
                work.day(),
                work.description(),
                work.amountCents(),
                clock.instant()));
    }

    @Transactional(readOnly = true)
    public List<EarningView> mine(AccountView caller, UUID organisationId, YearMonth month) {
        organisationAccessService.requireOwner(caller, organisationId);
        return ofMonth(organisationId, month);
    }

    @Transactional(readOnly = true)
    public List<EarningView> forFinance(AccountView caller, UUID organisationId, YearMonth month) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        return ofMonth(organisationId, month);
    }

    @Transactional(readOnly = true)
    public List<EarningView> disputed(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        return earningRepository.findByStatusOrderByDay(EarningStatus.DISPUTED).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional
    public EarningView dispute(AccountView caller, UUID organisationId, UUID earningId, String note) {
        organisationAccessService.requireOwner(caller, organisationId);
        Earning earning = earningRepository
                .findByIdForUpdate(earningId)
                .filter(found -> found.getOrganisationId().equals(organisationId))
                .orElseThrow(() -> new ResourceNotFoundException("This line does not exist."));
        if (earning.getStatementId() != null) {
            statementRepository
                    .findByIdForUpdate(earning.getStatementId())
                    .orElseThrow()
                    .takeOff(earning.getAmountCents());
        }
        earning.disputed(note.strip());
        auditService.recordForOrganisation(
                AuditAction.EARNING_DISPUTED, caller.id(), organisationId, "earning", earningId, Map.of());
        return toView(earning);
    }

    @Transactional
    public EarningView decide(AccountView caller, UUID earningId, int amountCents, String answer) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        Earning earning = earningRepository
                .findByIdForUpdate(earningId)
                .orElseThrow(() -> new ResourceNotFoundException("This line does not exist."));
        requireOther(caller, earning.getOrganisationId());
        if (earning.getKind() == EarningKind.DEDUCTION ? amountCents > 0 : amountCents < 0) {
            throw new InvalidInputException("A deduction stays below zero and pay stays above it.");
        }
        earning.decide(amountCents, answer.strip(), caller.id());
        auditService.recordForOrganisation(
                AuditAction.EARNING_DECIDED,
                caller.id(),
                earning.getOrganisationId(),
                "earning",
                earningId,
                Map.of("amountCents", String.valueOf(amountCents)));
        return toView(earning);
    }

    /** Takes money off the next statement. The partner sees the reason and can dispute it. */
    @Transactional
    public EarningView deduct(AccountView caller, UUID organisationId, int amountCents, LocalDate day, String reason) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        requireOther(caller, organisationId);
        Earning deduction = earningRepository.save(new Earning(
                organisationId,
                EarningKind.DEDUCTION,
                Ids.newId(),
                day,
                reason.strip(),
                -amountCents,
                clock.instant()));
        auditService.recordForOrganisation(
                AuditAction.EARNING_DEDUCTED,
                caller.id(),
                organisationId,
                "earning",
                deduction.getId(),
                Map.of("amountCents", String.valueOf(amountCents)));
        return toView(deduction);
    }

    private void requireOther(AccountView caller, UUID organisationId) {
        if (organisationAccessService.worksFor(caller.id(), organisationId)) {
            throw new OperationNotAllowedException("You cannot decide what your own organisation is paid.");
        }
    }

    private List<EarningView> ofMonth(UUID organisationId, YearMonth month) {
        return earningRepository
                .findByOrganisationIdAndDayBetweenOrderByDayAscCreatedAtAsc(
                        organisationId, month.atDay(1), month.atEndOfMonth())
                .stream()
                .map(this::toView)
                .toList();
    }

    private EarningView toView(Earning earning) {
        return new EarningView(
                earning.getId(),
                earning.getOrganisationId(),
                organisationNames.of(earning.getOrganisationId()),
                organisationMarketService.of(earning.getOrganisationId()),
                earning.getKind(),
                earning.getDay(),
                earning.getDescription(),
                earning.getAmountCents(),
                earning.getStatus(),
                earning.getDispute(),
                earning.getAnswer(),
                earning.getStatementId());
    }
}
