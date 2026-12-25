package com.poshanai.settings;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.identity.UserAccountService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.settings.internal.ParameterChange;
import com.poshanai.settings.internal.ParameterChangeRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Changing parameters: one person proposes, another decides, and nothing changes for today or the past. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class ParameterAdministrationService {

    /** The steps of the weekly clock, which only work in this order. */
    private static final List<BusinessParameter> WEEKLY_ORDER = List.of(
            BusinessParameter.WEEKLY_LOCK,
            BusinessParameter.PAYMENT_RETRY_END,
            BusinessParameter.KITCHEN_RESPONSE,
            BusinessParameter.SECOND_ROUND_END,
            BusinessParameter.FINAL_DECISION);

    private final ParameterChangeRepository parameterChangeRepository;
    private final SettingsService settingsService;
    private final StaffAccessService staffAccessService;
    private final UserAccountService userAccountService;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<ParameterView> all(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        LocalDate today = LocalDate.now(clock);
        return Arrays.stream(BusinessParameter.values())
                .map(parameter -> new ParameterView(
                        parameter, parameter.defaultValue(), settingsService.value(parameter, null, today)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ParameterChangeView> history(AccountView caller, BusinessParameter parameter) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        return views(parameterChangeRepository.findByParameterOrderByProposedAtDesc(parameter));
    }

    @Transactional(readOnly = true)
    public List<ParameterChangeView> undecided(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        return views(parameterChangeRepository.findByStatusOrderByProposedAt(ChangeStatus.PROPOSED));
    }

    @Transactional
    public ParameterChangeView propose(
            AccountView caller, BusinessParameter parameter, UUID areaId, String value, LocalDate effectiveFrom) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        parameter.check(value);
        requireFuture(effectiveFrom);
        requireOrder(parameter, areaId, value, effectiveFrom);
        ParameterChange change = parameterChangeRepository.save(ParameterChange.propose(
                parameter,
                areaId,
                value,
                settingsService.value(parameter, areaId, effectiveFrom),
                effectiveFrom,
                caller.id(),
                clock.instant()));
        record(AuditAction.PARAMETER_PROPOSED, caller, change);
        return views(List.of(change)).getFirst();
    }

    @Transactional
    public ParameterChangeView decide(AccountView caller, UUID changeId, boolean approve) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        ParameterChange change = parameterChangeRepository
                .findById(changeId)
                .orElseThrow(() -> new ResourceNotFoundException("This change does not exist."));
        if (approve) {
            requireFuture(change.getEffectiveFrom());
            requireOrder(change.getParameter(), change.getAreaId(), change.getValue(), change.getEffectiveFrom());
        }
        change.decide(approve, caller.id(), clock.instant());
        record(approve ? AuditAction.PARAMETER_APPROVED : AuditAction.PARAMETER_REJECTED, caller, change);
        return views(List.of(change)).getFirst();
    }

    private void requireFuture(LocalDate effectiveFrom) {
        if (!effectiveFrom.isAfter(LocalDate.now(clock))) {
            throw new InvalidInputException("The start date has to be in the future.");
        }
    }

    /** Checked on the start day and on every later day on which one of the steps moves, for every area concerned. */
    private void requireOrder(BusinessParameter changed, UUID areaId, String value, LocalDate from) {
        if (!WEEKLY_ORDER.contains(changed)) {
            return;
        }
        List<ParameterChange> approved =
                parameterChangeRepository.findByParameterInAndStatus(WEEKLY_ORDER, ChangeStatus.APPROVED);
        Set<LocalDate> days = new TreeSet<>(Set.of(from));
        approved.stream()
                .map(ParameterChange::getEffectiveFrom)
                .filter(day -> day.isAfter(from))
                .forEach(days::add);
        Set<UUID> areas = new HashSet<>();
        areas.add(areaId);
        if (areaId == null) {
            approved.stream().map(ParameterChange::getAreaId).forEach(areas::add);
        }
        for (UUID area : areas) {
            for (LocalDate day : days) {
                requireOrderOn(day, area, changed, replaced(approved, changed, areaId, area, from, day) ? value : null);
            }
        }
    }

    /** Whether the proposed value is the one in force for this area on this day. */
    private static boolean replaced(
            List<ParameterChange> approved,
            BusinessParameter changed,
            UUID proposedFor,
            UUID area,
            LocalDate from,
            LocalDate day) {
        return approved.stream()
                .filter(change -> change.getParameter() == changed
                        && !change.getEffectiveFrom().isAfter(day))
                .noneMatch(change -> Objects.equals(change.getAreaId(), proposedFor)
                        ? change.getEffectiveFrom().isAfter(from)
                        : proposedFor == null && Objects.equals(change.getAreaId(), area));
    }

    private void requireOrderOn(LocalDate day, UUID area, BusinessParameter changed, String newValue) {
        WeekMoment earlier = null;
        for (BusinessParameter step : WEEKLY_ORDER) {
            WeekMoment moment = step == changed && newValue != null
                    ? WeekMoment.parse(newValue)
                    : settingsService.weekMoment(step, area, day);
            if (earlier != null && moment.compareTo(earlier) <= 0) {
                throw new BusinessRuleViolationException(
                        "The weekly steps would no longer follow each other: " + step + " has to come later.");
            }
            earlier = moment;
        }
    }

    private void record(AuditAction action, AccountView caller, ParameterChange change) {
        auditService.record(
                action,
                caller.id(),
                null,
                "parameter_change",
                change.getId(),
                Map.of(
                        "parameter", change.getParameter().name(),
                        "from", change.getPreviousValue(),
                        "to", change.getValue(),
                        "effectiveFrom", change.getEffectiveFrom().toString()));
    }

    private List<ParameterChangeView> views(List<ParameterChange> changes) {
        Map<UUID, String> names = userAccountService.displayNames(changes.stream()
                .flatMap(change -> Stream.of(change.getProposedBy(), change.getDecidedBy()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        return changes.stream()
                .map(change -> new ParameterChangeView(
                        change.getId(),
                        change.getParameter(),
                        change.getAreaId(),
                        change.getPreviousValue(),
                        change.getValue(),
                        change.getEffectiveFrom(),
                        change.getStatus(),
                        names.getOrDefault(change.getProposedBy(), ""),
                        change.getProposedAt(),
                        change.getDecidedBy() == null ? null : names.getOrDefault(change.getDecidedBy(), ""),
                        change.getDecidedAt()))
                .toList();
    }
}
