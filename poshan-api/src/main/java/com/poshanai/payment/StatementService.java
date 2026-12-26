package com.poshanai.payment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.market.Market;
import com.poshanai.market.MarketService;
import com.poshanai.partner.OrganisationAccessService;
import com.poshanai.partner.OrganisationMarketService;
import com.poshanai.partner.OrganisationNames;
import com.poshanai.partner.PayoutDetailsService;
import com.poshanai.payment.internal.Earning;
import com.poshanai.payment.internal.EarningRepository;
import com.poshanai.payment.internal.Statement;
import com.poshanai.payment.internal.StatementRepository;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.JobRunner;
import com.poshanai.platform.OperationNotAllowedException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Monthly statements. The money itself is sent by bank transfer outside the platform and recorded here. */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class StatementService {

    private final StatementRepository statementRepository;
    private final EarningRepository earningRepository;
    private final OrganisationAccessService organisationAccessService;
    private final OrganisationNames organisationNames;
    private final OrganisationMarketService organisationMarketService;
    private final PayoutDetailsService payoutDetailsService;
    private final StaffAccessService staffAccessService;
    private final AuditService auditService;
    private final MarketService marketService;
    private final JobRunner jobRunner;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    /** Closes the month before this one, once per partner. A month that ends below zero goes on to the next. */
    @Transactional(propagation = Propagation.NEVER)
    public void closeLastMonth() {
        for (Market market : marketService.all()) {
            closeLastMonthIn(market);
        }
    }

    /** A month ends at midnight in the country the partner works in. */
    private void closeLastMonthIn(Market market) {
        YearMonth month = YearMonth.from(market.today(clock)).minusMonths(1);
        for (UUID organisationId : earningRepository.findOrganisationsDue(month.atEndOfMonth())) {
            if (!organisationMarketService.of(organisationId).equals(market.code())) {
                continue;
            }
            try {
                jobRunner.runOnce(
                        "partner-statement", organisationId + "/" + month, () -> close(organisationId, month));
            } catch (RuntimeException e) {
                log.error("Statement of partner {} failed; it is tried again in the next run", organisationId, e);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<StatementView> mine(AccountView caller, UUID organisationId) {
        organisationAccessService.requireOwner(caller, organisationId);
        return statementRepository.findByOrganisationIdOrderByMonthDesc(organisationId).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StatementView> unpaid(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        return statementRepository.findByStatusNotOrderByMonthAscCreatedAtAsc(StatementStatus.PAID).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional
    public StatementView approve(AccountView caller, UUID statementId) {
        Statement statement = forDecision(caller, statementId);
        statement.approve(caller.id(), clock.instant());
        audit(AuditAction.STATEMENT_APPROVED, caller, statement);
        return toView(statement);
    }

    /** Records a bank transfer that finance has made. Without checked bank details there is nowhere to send it. */
    @Transactional
    public StatementView recordPayment(AccountView caller, UUID statementId, LocalDate paidOn, String bankReference) {
        Statement statement = forDecision(caller, statementId);
        if (!payoutDetailsService.known(statement.getOrganisationId())) {
            throw new BusinessRuleViolationException("This partner has no approved bank details, so the pay is held.");
        }
        statement.paid(caller.id(), paidOn, bankReference.strip());
        audit(AuditAction.STATEMENT_PAID, caller, statement);
        return toView(statement);
    }

    private void close(UUID organisationId, YearMonth month) {
        List<Earning> due = earningRepository.findDue(organisationId, month.atEndOfMonth());
        int total = due.stream().mapToInt(Earning::getAmountCents).sum();
        if (total <= 0) {
            return;
        }
        Statement statement =
                statementRepository.save(new Statement(organisationId, month.atDay(1), total, clock.instant()));
        due.forEach(earning -> earning.putOn(statement.getId()));
        applicationEventPublisher.publishEvent(new StatementReady(
                statement.getId(),
                organisationId,
                statement.getMonth(),
                total,
                payoutDetailsService.known(organisationId)));
    }

    private Statement forDecision(AccountView caller, UUID statementId) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        Statement statement = statementRepository
                .findByIdForUpdate(statementId)
                .orElseThrow(() -> new ResourceNotFoundException("This statement does not exist."));
        if (organisationAccessService.worksFor(caller.id(), statement.getOrganisationId())) {
            throw new OperationNotAllowedException("You cannot decide what your own organisation is paid.");
        }
        return statement;
    }

    private void audit(AuditAction action, AccountView caller, Statement statement) {
        auditService.recordForOrganisation(
                action,
                caller.id(),
                statement.getOrganisationId(),
                "statement",
                statement.getId(),
                Map.of("totalCents", String.valueOf(statement.getTotalCents())));
    }

    private StatementView toView(Statement statement) {
        return new StatementView(
                statement.getId(),
                statement.getOrganisationId(),
                organisationNames.of(statement.getOrganisationId()),
                organisationMarketService.of(statement.getOrganisationId()),
                statement.getMonth(),
                statement.getStatus(),
                statement.getTotalCents(),
                lines(earningRepository.findByStatementIdOrderByDayAscCreatedAtAsc(statement.getId())),
                payoutDetailsService.known(statement.getOrganisationId()),
                statement.getPaidOn(),
                statement.getBankReference());
    }

    private static List<StatementLine> lines(List<Earning> earnings) {
        Map<List<Object>, List<Earning>> equal = earnings.stream()
                .collect(Collectors.groupingBy(
                        earning -> List.of(earning.getKind(), earning.getDescription(), earning.getAmountCents()),
                        LinkedHashMap::new,
                        Collectors.toList()));
        return equal.values().stream()
                .map(same -> new StatementLine(
                        same.getFirst().getKind(),
                        same.getFirst().getDescription(),
                        same.size(),
                        same.getFirst().getAmountCents(),
                        same.size() * same.getFirst().getAmountCents()))
                .toList();
    }
}
