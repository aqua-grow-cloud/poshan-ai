package com.poshanai.offering;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.partner.OrganisationAccessService;
import com.poshanai.partner.OrganisationType;
import com.poshanai.partner.PartnerEligibilityService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.OperationNotAllowedException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Who may write and who may review content. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class AuthorAccessService {

    private final OrganisationAccessService organisationAccessService;
    private final PartnerEligibilityService partnerEligibilityService;
    private final StaffAccessService staffAccessService;
    private final Clock clock;

    void requireAuthor(AccountView caller, UUID organisationId) {
        if (organisationAccessService.requireMember(caller, organisationId).type() != OrganisationType.NUTRITIONIST) {
            throw new OperationNotAllowedException("Only nutritionists write recipes and plans.");
        }
    }

    /** Drafts are allowed before the check of the nutritionist, publishing is not. */
    void requireApprovedAuthor(AccountView caller, UUID organisationId) {
        requireAuthor(caller, organisationId);
        if (!partnerEligibilityService.organisationMayWork(organisationId, LocalDate.now(clock))) {
            throw new BusinessRuleViolationException(
                    "You can publish once your qualification has been checked and while its evidence is valid.");
        }
    }

    void requireAuthorOrReviewer(AccountView caller, UUID organisationId, ContentStatus status) {
        boolean reviewer = status != ContentStatus.DRAFT
                && staffAccessService.permissionsOf(caller.id()).contains(StaffPermission.CONTENT_REVIEW);
        if (!reviewer) {
            requireAuthor(caller, organisationId);
        }
    }

    void requireReviewer(AccountView caller, UUID organisationId) {
        staffAccessService.require(caller, StaffPermission.CONTENT_REVIEW);
        if (organisationAccessService.worksFor(caller.id(), organisationId)) {
            throw new OperationNotAllowedException("Somebody else has to review content of your own organisation.");
        }
    }

    static void requireUnchanged(long seen, Long current) {
        if (current != null && seen != current) {
            throw new BusinessRuleViolationException(
                    "Somebody else changed this meanwhile. Reload it and make your change again.");
        }
    }
}
