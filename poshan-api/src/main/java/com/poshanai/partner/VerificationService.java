package com.poshanai.partner;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.ConsentService;
import com.poshanai.identity.ConsentType;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.identity.UserAccountService;
import com.poshanai.market.LegalDocument;
import com.poshanai.market.LegalTexts;
import com.poshanai.market.Market;
import com.poshanai.market.MarketService;
import com.poshanai.partner.internal.BankAccount;
import com.poshanai.partner.internal.Kitchen;
import com.poshanai.partner.internal.KitchenRepository;
import com.poshanai.partner.internal.Organisation;
import com.poshanai.partner.internal.OrganisationRepository;
import com.poshanai.partner.internal.PartnerDocument;
import com.poshanai.partner.internal.PartnerDocumentRepository;
import com.poshanai.partner.internal.Verification;
import com.poshanai.partner.internal.VerificationRepository;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.OperationNotAllowedException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.platform.UploadedFiles;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Partner checks from both sides: partners fill in and submit, staff check documents and decide. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class VerificationService {

    private final VerificationRepository verificationRepository;
    private final PartnerDocumentRepository partnerDocumentRepository;
    private final OrganisationRepository organisationRepository;
    private final KitchenRepository kitchenRepository;
    private final OrganisationMarketService organisationMarketService;
    private final MarketService marketService;
    private final LegalTexts legalTexts;
    private final OrganisationAccessService organisationAccessService;
    private final PartnerEligibilityService partnerEligibilityService;
    private final StaffAccessService staffAccessService;
    private final UserAccountService userAccountService;
    private final ConsentService consentService;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<VerificationView> mine(AccountView caller, UUID organisationId) {
        organisationAccessService.requireOwner(caller, organisationId);
        return verificationRepository.findByOrganisationId(organisationId).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional
    public VerificationView describe(AccountView caller, UUID verificationId, VerificationDetails details) {
        Verification verification = own(caller, verificationId);
        Market market = marketService.require(organisationMarketService.of(verification.getOrganisationId()));
        BankAccount account = new BankAccount(details.iban(), details.accountNumber(), details.bankCode())
                .check(market.bankAccount());
        String foodLicence = verification.getType() == OrganisationType.KITCHEN && market.foodLicence() != null
                ? market.foodLicence().check(details.foodLicence())
                : null;
        String taxNumber = market.partnerTaxNumber().check(details.taxNumber());
        verification.describe(
                details,
                taxNumber,
                market.salesTaxNumber(details.salesTaxNumber(), taxNumber),
                account,
                foodLicence,
                clock.instant());
        record(AuditAction.PARTNER_DETAILS_CHANGED, caller, verification, Map.of());
        return toView(verification);
    }

    /** Also possible after approval: that is how an expiring document is replaced. */
    @Transactional
    public DocumentView addDocument(
            AccountView caller,
            UUID verificationId,
            DocumentType type,
            DocumentFile file,
            LocalDate issuedOn,
            LocalDate expiresOn) {
        Verification verification = own(caller, verificationId);
        LocalDate today = LocalDate.now(clock);
        if (issuedOn.isAfter(today)) {
            throw new InvalidInputException("The issue date is in the future.");
        }
        if (expiresOn != null && !expiresOn.isAfter(today)) {
            throw new InvalidInputException("This document has already expired.");
        }
        UploadedFiles.check(file.contentType(), file.content());
        PartnerDocument document = partnerDocumentRepository.save(
                new PartnerDocument(verificationId, type, file, issuedOn, expiresOn, caller.id(), clock.instant()));
        record(AuditAction.PARTNER_DOCUMENT_ADDED, caller, verification, Map.of("type", type.name()));
        return toView(document);
    }

    @Transactional
    public VerificationView submit(AccountView caller, UUID verificationId, String termsVersion) {
        Verification verification = own(caller, verificationId);
        userAccountService.requireVerifiedEmail(caller.id());
        legalTexts.requireCurrent(
                organisationMarketService.of(verification.getOrganisationId()),
                LegalDocument.PARTNER_TERMS,
                termsVersion);
        if (!verification.isComplete()) {
            throw new BusinessRuleViolationException("Fill in all details first.");
        }
        Set<DocumentType> uploaded = documentsOf(verification).stream()
                .filter(document -> document.getResult() != CheckResult.FAILED)
                .map(PartnerDocument::getType)
                .collect(Collectors.toSet());
        Set<DocumentType> missing = EnumSet.copyOf(mandatoryFor(verification));
        missing.removeAll(uploaded);
        if (!missing.isEmpty()) {
            throw new BusinessRuleViolationException("These documents are missing: " + missing + ".");
        }
        verification.submit(clock.instant());
        consentService.grant(caller.id(), ConsentType.PARTNER_TERMS, termsVersion);
        record(AuditAction.PARTNER_SUBMITTED, caller, verification, Map.of());
        return toView(verification);
    }

    @Transactional(readOnly = true)
    public List<VerificationView> withStatus(AccountView caller, VerificationStatus status) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        return verificationRepository.findByStatusOrderBySubmittedAt(status).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional
    public DocumentView checkDocument(
            AccountView caller, UUID verificationId, UUID documentId, CheckResult result, LocalDate validUntil) {
        Verification verification = forReview(caller, verificationId);
        PartnerDocument document = document(verificationId, documentId);
        if (validUntil != null && !validUntil.isAfter(LocalDate.now(clock))) {
            throw new InvalidInputException("The end date has to be in the future.");
        }
        document.check(result, validUntil, caller.id(), clock.instant());
        record(
                AuditAction.PARTNER_DOCUMENT_CHECKED,
                caller,
                verification,
                Map.of("type", document.getType().name(), "result", result.name()));
        return toView(document);
    }

    @Transactional
    public VerificationView decide(
            AccountView caller, UUID verificationId, VerificationStatus decision, String reason) {
        Verification verification = forReview(caller, verificationId);
        if (decision == VerificationStatus.SUBMITTED || decision == VerificationStatus.DRAFT) {
            throw new InvalidInputException("This is not a decision.");
        }
        if (decision == VerificationStatus.APPROVED) {
            Set<DocumentType> missing = partnerEligibilityService.missingOn(verification, LocalDate.now(clock));
            if (!missing.isEmpty()) {
                throw new BusinessRuleViolationException(
                        "These documents are missing, unchecked or expired: " + missing + ".");
            }
        }
        VerificationStatus before = verification.getStatus();
        verification.decide(decision, reason.strip(), caller.id(), clock.instant());
        record(
                AuditAction.PARTNER_DECIDED,
                caller,
                verification,
                Map.of("from", before.name(), "to", decision.name(), "reason", reason.strip()));
        applicationEventPublisher.publishEvent(new VerificationDecided(
                Ids.newId(),
                verification.getOrganisationId(),
                verification.getKitchenId(),
                before,
                decision,
                reason.strip()));
        return toView(verification);
    }

    /** For the partner's owners and for staff who check partners. Every opening by staff is on record. */
    @Transactional
    public DocumentFile open(AccountView caller, UUID verificationId, UUID documentId) {
        Verification verification = find(verificationId);
        if (staffAccessService.permissionsOf(caller.id()).contains(StaffPermission.OPERATIONS)) {
            record(
                    AuditAction.PARTNER_DOCUMENT_READ,
                    caller,
                    verification,
                    Map.of("documentId", documentId.toString()));
        } else {
            organisationAccessService.requireOwner(caller, verification.getOrganisationId());
        }
        PartnerDocument document = document(verificationId, documentId);
        return new DocumentFile(document.getFileName(), document.getContentType(), document.getContent());
    }

    private Verification own(AccountView caller, UUID verificationId) {
        Verification verification = find(verificationId);
        organisationAccessService.requireOwner(caller, verification.getOrganisationId());
        return verification;
    }

    private Verification forReview(AccountView caller, UUID verificationId) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        Verification verification = find(verificationId);
        if (organisationAccessService.worksFor(caller.id(), verification.getOrganisationId())) {
            throw new OperationNotAllowedException("You work for this partner, so somebody else has to decide.");
        }
        return verification;
    }

    private Verification find(UUID verificationId) {
        return verificationRepository
                .findById(verificationId)
                .orElseThrow(() -> new ResourceNotFoundException("This organisation does not exist."));
    }

    private PartnerDocument document(UUID verificationId, UUID documentId) {
        return partnerDocumentRepository
                .findByIdAndVerificationId(documentId, verificationId)
                .orElseThrow(() -> new ResourceNotFoundException("This document does not exist."));
    }

    private List<PartnerDocument> documentsOf(Verification verification) {
        return partnerDocumentRepository.findByVerificationIdOrderByUploadedAt(verification.getId());
    }

    private static Set<DocumentType> mandatoryFor(Verification verification) {
        return DocumentType.mandatoryFor(verification.getType(), verification.getVehicle());
    }

    private void record(
            AuditAction action, AccountView caller, Verification verification, Map<String, String> metadata) {
        auditService.recordForOrganisation(
                action, caller.id(), verification.getOrganisationId(), "verification", verification.getId(), metadata);
    }

    private VerificationView toView(Verification verification) {
        Organisation organisation = organisationRepository
                .findById(verification.getOrganisationId())
                .orElseThrow();
        return new VerificationView(
                verification.getId(),
                verification.getOrganisationId(),
                organisation.getName(),
                organisation.getMarket(),
                verification.getType(),
                verification.getKitchenId(),
                verification.getKitchenId() == null
                        ? null
                        : kitchenRepository
                                .findById(verification.getKitchenId())
                                .map(Kitchen::getName)
                                .orElse(""),
                verification.getStatus(),
                verification.getReason(),
                verification.getDecidedAt(),
                verification.getLegalName(),
                verification.getTaxNumber(),
                verification.getSalesTaxNumber(),
                verification.accountEnding(),
                verification.getBankCode(),
                verification.getFoodLicence(),
                verification.getPublicTitle(),
                verification.getQualification(),
                verification.getIssuer(),
                verification.getVehicle(),
                verification.isInsulatedTransport(),
                documentsOf(verification).stream()
                        .map(VerificationService::toView)
                        .toList(),
                partnerEligibilityService.missingOn(verification, LocalDate.now(clock)));
    }

    private static DocumentView toView(PartnerDocument document) {
        return new DocumentView(
                document.getId(),
                document.getType(),
                document.getFileName(),
                document.getIssuedOn(),
                document.getExpiresOn(),
                document.getResult(),
                document.getValidUntil());
    }
}
