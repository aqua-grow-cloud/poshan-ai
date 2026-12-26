package com.poshanai.identity;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.internal.StaffGrant;
import com.poshanai.identity.internal.StaffGrantRepository;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.OperationNotAllowedException;
import java.time.Clock;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The platform's own staff and what each of them may do. The platform operator hands out permissions but does not
 * hold them automatically: whoever wants to work with one has to be granted it, and that is on record.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class StaffAccessService {

    private final StaffGrantRepository staffGrantRepository;
    private final UserAccountService userAccountService;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public void require(AccountView caller, StaffPermission permission) {
        if (!staffGrantRepository.existsByUserIdAndPermission(caller.id(), permission)) {
            throw new OperationNotAllowedException("You need the " + permission + " permission to do this.");
        }
    }

    @Transactional(readOnly = true)
    public Set<StaffPermission> permissionsOf(UUID userId) {
        return staffGrantRepository.findByUserId(userId).stream()
                .map(StaffGrant::getPermission)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(StaffPermission.class)));
    }

    /** Whom to tell about something that needs this permission. */
    @Transactional(readOnly = true)
    public List<UUID> holdersOf(StaffPermission permission) {
        return staffGrantRepository.findByPermission(permission).stream()
                .map(StaffGrant::getUserId)
                .toList();
    }

    /** Everybody who has a permission, by name. */
    @Transactional(readOnly = true)
    public List<StaffMemberView> staff(AccountView caller) {
        requireOperator(caller);
        Map<UUID, Set<StaffPermission>> permissions = new HashMap<>();
        for (StaffGrant grant : staffGrantRepository.findAll()) {
            permissions
                    .computeIfAbsent(grant.getUserId(), user -> EnumSet.noneOf(StaffPermission.class))
                    .add(grant.getPermission());
        }
        return userAccountService.accounts(permissions.keySet()).stream()
                .map(account -> new StaffMemberView(
                        account.id(), account.displayName(), account.email(), permissions.get(account.id())))
                .toList();
    }

    @Transactional
    public void grant(AccountView caller, String email, StaffPermission permission) {
        requireOperator(caller);
        UUID userId = accountOf(email);
        if (staffGrantRepository.existsByUserIdAndPermission(userId, permission)) {
            return;
        }
        staffGrantRepository.save(StaffGrant.of(userId, permission, caller.id(), clock.instant()));
        auditService.record(
                AuditAction.STAFF_PERMISSION_GRANTED,
                caller.id(),
                null,
                "user_account",
                userId,
                Map.of("permission", permission.name()));
    }

    @Transactional
    public void revoke(AccountView caller, String email, StaffPermission permission) {
        requireOperator(caller);
        UUID userId = accountOf(email);
        staffGrantRepository.findByUserIdAndPermission(userId, permission).ifPresent(grant -> {
            staffGrantRepository.delete(grant);
            auditService.record(
                    AuditAction.STAFF_PERMISSION_REVOKED,
                    caller.id(),
                    null,
                    "user_account",
                    userId,
                    Map.of("permission", permission.name()));
        });
    }

    private UUID accountOf(String email) {
        return userAccountService
                .findVerifiedByEmail(email)
                .map(AccountView::id)
                .orElseThrow(() -> new InvalidInputException("No account with this confirmed email exists."));
    }

    private static void requireOperator(AccountView caller) {
        if (!caller.operator()) {
            throw new OperationNotAllowedException("Only the platform operator can do this.");
        }
    }
}
