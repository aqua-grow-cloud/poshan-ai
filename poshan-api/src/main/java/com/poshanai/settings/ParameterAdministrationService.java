package com.poshanai.settings;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.identity.UserAccountService;
import com.poshanai.market.MarketService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.settings.internal.ParameterChange;
import com.poshanai.settings.internal.ParameterChangeRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
    private final MarketParameters marketParameters;
    private final MarketService marketService;
    private final AreaMarkets areaMarkets;
    private final StaffAccessService staffAccessService;
    private final UserAccountService userAccountService;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<ParameterView> all(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        return Arrays.stream(BusinessParameter.values())
                .map(parameter -> new ParameterView(
                        parameter,
                        parameter.isAmount(),
                        marketService.all().stream()
                                .map(market -> new ParameterView.MarketValue(
                                        market.code(),
                                        marketParameters.startOf(parameter, market.code()),
                                        settingsService.value(
                                                parameter,
                                                new ParameterScope(market.code(), null),
                                                market.today(clock))))
                                .toList()))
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

    /**
     * @param marketCode the market it counts in, or null for all of them
     * @param areaId the area it counts in, whose market is then known, or null for all of them
     */
    @Transactional
    public ParameterChangeView propose(
            AccountView caller,
            BusinessParameter parameter,
            String marketCode,
            UUID areaId,
            String value,
            LocalDate effectiveFrom) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        ParameterScope scope = scopeOf(marketCode, areaId);
        if (parameter.isAmount() && scope.market() == null) {
            throw new InvalidInputException("An amount of money needs a country or an area.");
        }
        marketParameters.check(parameter, scope.market(), value);
        ParameterChange change = ParameterChange.propose(
                parameter,
                scope.market(),
                scope.areaId(),
                value,
                settingsService.value(parameter, scope, effectiveFrom),
                effectiveFrom,
                caller.id(),
                clock.instant());
        requireFuture(change);
        requireOrder(change);
        parameterChangeRepository.save(change);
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
            requireFuture(change);
            requireOrder(change);
        }
        change.decide(approve, caller.id(), clock.instant());
        record(approve ? AuditAction.PARAMETER_APPROVED : AuditAction.PARAMETER_REJECTED, caller, change);
        return views(List.of(change)).getFirst();
    }

    private ParameterScope scopeOf(String marketCode, UUID areaId) {
        if (areaId == null) {
            return new ParameterScope(
                    marketCode == null
                            ? null
                            : marketService.require(marketCode).code(),
                    null);
        }
        String market = areaMarkets.of(areaId);
        if (marketCode != null && !marketCode.equals(market)) {
            throw new InvalidInputException("This area is in another country.");
        }
        return new ParameterScope(market, areaId);
    }

    /** The day has to lie ahead in every market the change is for; it begins first in the east. */
    private void requireFuture(ParameterChange change) {
        boolean ahead = marketService.all().stream()
                .filter(market ->
                        change.getMarket() == null || change.getMarket().equals(market.code()))
                .allMatch(market -> change.getEffectiveFrom().isAfter(market.today(clock)));
        if (!ahead) {
            throw new InvalidInputException("The start date has to be in the future.");
        }
    }

    /** Checked on the start day and on every later day on which one of the steps moves, wherever the change counts. */
    private void requireOrder(ParameterChange proposed) {
        if (!WEEKLY_ORDER.contains(proposed.getParameter())) {
            return;
        }
        List<ParameterChange> approved =
                parameterChangeRepository.findByParameterInAndStatusOrderByEffectiveFromDescDecidedAtDesc(
                        WEEKLY_ORDER, ChangeStatus.APPROVED);
        // The proposed change would be the latest decision, so it comes before others that start on the same day.
        List<ParameterChange> all = Stream.concat(Stream.of(proposed), approved.stream())
                .sorted(Comparator.comparing(ParameterChange::getEffectiveFrom).reversed())
                .toList();
        List<LocalDate> days = all.stream()
                .map(ParameterChange::getEffectiveFrom)
                .filter(day -> !day.isBefore(proposed.getEffectiveFrom()))
                .distinct()
                .toList();
        for (ParameterScope scope : concerned(proposed, approved)) {
            days.forEach(day -> requireOrderOn(day, scope, all));
        }
    }

    /** Where the change counts, and every place inside it that has values of its own. */
    private Set<ParameterScope> concerned(ParameterChange proposed, List<ParameterChange> approved) {
        ParameterScope own = ParameterScope.of(proposed);
        Set<ParameterScope> scopes = new LinkedHashSet<>(Set.of(own));
        if (own.areaId() == null) {
            approved.stream()
                    .map(ParameterScope::of)
                    .filter(scope -> own.market() == null || own.market().equals(scope.market()))
                    .forEach(scopes::add);
        }
        if (own.market() == null) {
            marketService.all().forEach(market -> scopes.add(new ParameterScope(market.code(), null)));
        }
        return scopes;
    }

    private void requireOrderOn(LocalDate day, ParameterScope scope, List<ParameterChange> changes) {
        WeekMoment earlier = null;
        for (BusinessParameter step : WEEKLY_ORDER) {
            List<ParameterChange> ofStep = changes.stream()
                    .filter(change -> change.getParameter() == step)
                    .toList();
            WeekMoment moment = WeekMoment.parse(
                    scope.valueFrom(ofStep, day).orElseGet(() -> marketParameters.startOf(step, scope.market())));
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
                        "market", Objects.requireNonNullElse(change.getMarket(), "ALL"),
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
                        change.getMarket(),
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
