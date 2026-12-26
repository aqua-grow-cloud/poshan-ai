package com.poshanai.identity;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.internal.UserAccount;
import com.poshanai.identity.internal.UserAccountRepository;
import com.poshanai.platform.AuthenticationRequiredException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.OperationNotAllowedException;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The application account of a signed-in person. Accounts are created and refreshed by {@link #provision}
 * when a person authenticates; requests only {@link #find} them. The account is always looked up by the
 * login id from the validated identity, never by anything the client sends.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class UserAccountService {

    private static final String OPERATOR_ROLE = "PLATFORM_OPERATOR";

    private final UserAccountRepository userAccountRepository;
    private final AuditService auditService;
    private final Clock clock;

    /**
     * Creates the account if this login id is new, otherwise refreshes name, email and operator flag.
     * Never refuses anyone: a login id whose email already belongs to another account gets no account (and
     * an audit event), so {@link #find} refuses it. Linking by email would let anyone who can create an
     * identity with that email take over the account.
     */
    @Transactional
    public void provision(CurrentUser caller) {
        if (!caller.isIdentifiable()) {
            return;
        }
        Instant now = clock.instant();
        boolean operator = caller.hasRole(OPERATOR_ROLE);
        UserAccount existing =
                userAccountRepository.findByLoginId(caller.loginId()).orElse(null);
        if (existing != null) {
            existing.syncFromIdentityProvider(caller.email(), caller.nameOrEmail(), operator, now);
            return;
        }
        if (userAccountRepository.existsByEmail(caller.email())) {
            log.warn("Refused a new login id: its email already belongs to another account");
            auditService.record(
                    AuditAction.LOGIN_REFUSED,
                    null,
                    null,
                    "user_account",
                    null,
                    Map.of("reason", "EMAIL_ALREADY_LINKED"));
            return;
        }
        // Insert-if-absent is atomic, so simultaneous first requests cannot create two accounts.
        userAccountRepository.insertIfAbsent(
                Ids.newId(), caller.loginId(), caller.email(), caller.nameOrEmail(), operator, now);
    }

    /**
     * Reads the caller's account. A missing account means no authentication has happened since accounts were
     * introduced (an older browser session): the person signs in again, which creates it.
     */
    @Transactional(readOnly = true)
    public AccountView find(CurrentUser caller) {
        if (!caller.isIdentifiable()) {
            throw new OperationNotAllowedException("Your account has no email address.");
        }
        UserAccount account =
                userAccountRepository.findByLoginId(caller.loginId()).orElseThrow(() -> missingAccount(caller));
        account.ensureActive();
        return toView(account);
    }

    /**
     * The active account with this email, if any. It tells whether an email is registered, so only a caller that
     * has already checked for the platform operator may use it.
     */
    @Transactional(readOnly = true)
    public Optional<AccountView> findActiveByEmail(String email) {
        return userAccountRepository
                .findByEmail(email.strip())
                .filter(UserAccount::isActive)
                .map(UserAccountService::toView);
    }

    /**
     * The same, but only when the person has proved that the email is theirs. For handing out rights: otherwise
     * somebody could sign up with another person's address and receive what was meant for them.
     */
    @Transactional(readOnly = true)
    public Optional<AccountView> findVerifiedByEmail(String email) {
        return findActiveByEmail(email).filter(account -> isEmailVerified(account.id()));
    }

    /** Refuses a caller who has not proved that the email is theirs. */
    @Transactional(readOnly = true)
    public void requireVerifiedEmail(UUID accountId) {
        if (!isEmailVerified(accountId)) {
            throw new OperationNotAllowedException("Confirm your email address first.");
        }
    }

    @Transactional(readOnly = true)
    public boolean isEmailVerified(UUID accountId) {
        return userAccountRepository
                .findById(accountId)
                .map(account -> account.getEmailVerifiedAt() != null)
                .orElse(false);
    }

    /** For sending a message to an active account; empty when there is nobody to write to. */
    @Transactional(readOnly = true)
    public Optional<AccountView> findActive(UUID accountId) {
        return userAccountRepository
                .findById(accountId)
                .filter(UserAccount::isActive)
                .map(UserAccountService::toView);
    }

    /** Stores a new display name after the identity provider accepted it. The audit event holds no name. */
    @Transactional
    public AccountView changeDisplayName(UUID accountId, String displayName) {
        UserAccount account = userAccountRepository
                .findById(accountId)
                .orElseThrow(() -> new AuthenticationRequiredException("Sign in again to continue."));
        account.changeDisplayName(displayName, clock.instant());
        auditService.record(AuditAction.ACCOUNT_NAME_CHANGED, accountId, null, "user_account", accountId, Map.of());
        return toView(account);
    }

    /** Display names for a set of users, for screens that list people. Unknown ids are simply absent. */
    @Transactional(readOnly = true)
    public Map<UUID, String> displayNames(Collection<UUID> userIds) {
        return userAccountRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(UserAccount::getId, UserAccount::getDisplayName, (a, b) -> a));
    }

    /** The accounts of a set of people, by name, with their emails: for the platform operator only. */
    @Transactional(readOnly = true)
    public List<AccountView> accounts(Collection<UUID> userIds) {
        return userAccountRepository.findAllById(userIds).stream()
                .map(UserAccountService::toView)
                .sorted(Comparator.comparing(AccountView::displayName).thenComparing(AccountView::email))
                .toList();
    }

    private RuntimeException missingAccount(CurrentUser caller) {
        if (userAccountRepository.existsByEmail(caller.email())) {
            return new OperationNotAllowedException(
                    "This email is already linked to another account. Ask the platform operator.");
        }
        return new AuthenticationRequiredException("Sign in again to continue.");
    }

    private static AccountView toView(UserAccount account) {
        return new AccountView(
                account.getId(),
                account.getLoginId(),
                account.getEmail(),
                account.getDisplayName(),
                account.isPlatformOperator());
    }
}
