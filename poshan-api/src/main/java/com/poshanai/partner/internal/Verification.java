package com.poshanai.partner.internal;

import com.poshanai.partner.OrganisationType;
import com.poshanai.partner.Vehicle;
import com.poshanai.partner.VerificationDetails;
import com.poshanai.partner.VerificationStatus;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "partner", name = "verification")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Verification extends AssignedIdEntity {

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Column(name = "kitchen_id", updatable = false)
    private UUID kitchenId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private OrganisationType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationStatus status;

    @Column(name = "legal_name")
    private String legalName;

    @Column(name = "tax_number")
    private String taxNumber;

    /** Null for a partner who is not registered for the tax on sales, or where there is no such number. */
    @Column(name = "sales_tax_number")
    private String salesTaxNumber;

    private String iban;

    @Column(name = "account_number")
    private String accountNumber;

    @Column(name = "bank_code")
    private String bankCode;

    @Column(name = "food_licence")
    private String foodLicence;

    @Column(name = "public_title")
    private String publicTitle;

    private String qualification;

    private String issuer;

    @Enumerated(EnumType.STRING)
    private Vehicle vehicle;

    @Column(name = "insulated_transport", nullable = false)
    private boolean insulatedTransport;

    private String reason;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    public Verification(UUID organisationId, UUID kitchenId, OrganisationType type, Instant now) {
        super(Ids.newId());
        this.organisationId = organisationId;
        this.kitchenId = kitchenId;
        this.type = type;
        this.status = VerificationStatus.DRAFT;
        this.updatedAt = now;
    }

    /** What was checked stays as it was checked: details change only before the check or when more was asked for. */
    public void describe(
            VerificationDetails details,
            String taxNumber,
            String salesTaxNumber,
            BankAccount account,
            String foodLicence,
            Instant now) {
        if (status != VerificationStatus.DRAFT && status != VerificationStatus.MORE_NEEDED) {
            throw new BusinessRuleViolationException("These details are being checked or have been checked already.");
        }
        this.legalName = details.legalName();
        this.taxNumber = taxNumber;
        this.salesTaxNumber = salesTaxNumber;
        this.iban = account.iban();
        this.accountNumber = account.accountNumber();
        this.bankCode = account.bankCode();
        this.foodLicence = foodLicence;
        this.publicTitle = details.publicTitle();
        this.qualification = details.qualification();
        this.issuer = details.issuer();
        this.vehicle = details.vehicle();
        this.insulatedTransport = details.insulatedTransport();
        this.updatedAt = now;
    }

    public void submit(Instant now) {
        moveTo(VerificationStatus.SUBMITTED, now);
        this.submittedAt = now;
    }

    public void decide(VerificationStatus target, String reason, UUID reviewer, Instant now) {
        moveTo(target, now);
        this.reason = reason;
        this.decidedBy = reviewer;
        this.decidedAt = now;
    }

    public boolean isComplete() {
        return legalName != null
                && taxNumber != null
                && hasBankAccount()
                && switch (type) {
                    case NUTRITIONIST -> publicTitle != null && qualification != null && issuer != null;
                    case KITCHEN -> true;
                    case DELIVERY -> vehicle != null;
                };
    }

    public boolean hasBankAccount() {
        return iban != null || accountNumber != null;
    }

    /** The last four characters, enough to recognise the account by; null without one. */
    public String accountEnding() {
        String number = iban != null ? iban : accountNumber;
        return number == null ? null : number.substring(number.length() - 4);
    }

    private void moveTo(VerificationStatus target, Instant now) {
        if (!status.canMoveTo(target)) {
            throw new BusinessRuleViolationException("This cannot go from " + status + " to " + target + ".");
        }
        this.status = target;
        this.updatedAt = now;
    }
}
