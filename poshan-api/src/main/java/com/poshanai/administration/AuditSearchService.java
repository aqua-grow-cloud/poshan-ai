package com.poshanai.administration;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditCriteria;
import com.poshanai.audit.AuditEntryView;
import com.poshanai.audit.AuditLog;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.identity.UserAccountService;
import com.poshanai.platform.InvalidInputException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Searching the audit log. Only with the audit permission, and every search is an entry of its own. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AuditSearchService {

    private final AuditLog auditLog;
    private final AuditService auditService;
    private final StaffAccessService staffAccessService;
    private final UserAccountService userAccountService;

    @Transactional
    public List<AuditSearchView> search(AccountView caller, AuditCriteria criteria, String purpose) {
        staffAccessService.require(caller, StaffPermission.AUDIT);
        boolean aboutPerson = criteria.actorUserId() != null
                || criteria.targetId() != null
                        && userAccountService.findActive(criteria.targetId()).isPresent();
        if (aboutPerson && (purpose == null || purpose.isBlank())) {
            throw new InvalidInputException("State why you are searching for a person.");
        }
        List<AuditEntryView> entries = auditLog.search(criteria);
        auditService.record(
                AuditAction.AUDIT_SEARCHED,
                caller.id(),
                null,
                "audit_event",
                criteria.targetId() != null ? criteria.targetId() : criteria.actorUserId(),
                Map.of("purpose", purpose == null ? "" : purpose.strip(), "entries", String.valueOf(entries.size())));
        Map<UUID, String> names = userAccountService.displayNames(entries.stream()
                .map(AuditEntryView::actorUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        return entries.stream().map(entry -> AuditSearchView.of(entry, names)).toList();
    }
}
