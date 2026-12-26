package com.poshanai.payment.internal;

import com.poshanai.payment.ChargeOrder;
import com.poshanai.payment.ChargeStatus;
import com.poshanai.payment.MoneyLine;
import com.poshanai.payment.PaymentProvider;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "payment", name = "charge")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Charge extends AssignedIdEntity {

    @Column(nullable = false, updatable = false)
    private UUID reference;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    /** The country whose currency every amount here is in. */
    @Column(nullable = false, updatable = false)
    private String market;

    @Column(name = "amount_cents", nullable = false, updatable = false)
    private int amountCents;

    @Column(name = "refunded_cents", nullable = false)
    private int refundedCents;

    @Column(name = "payment_method", nullable = false)
    private String paymentMethod;

    @Column(nullable = false, updatable = false)
    private String recipient;

    /** The state something is delivered to; null where addresses have none. */
    @Column(updatable = false)
    private String region;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChargeStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "action_url")
    private String actionUrl;

    @ElementCollection
    @CollectionTable(schema = "payment", name = "charge_line", joinColumns = @JoinColumn(name = "charge_id"))
    @OrderColumn(name = "position")
    private List<MoneyLine> lines = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Version
    private Long version;

    public Charge(ChargeOrder order, Instant now) {
        super(Ids.newId());
        this.reference = order.reference();
        this.userId = order.userId();
        this.market = order.market();
        this.amountCents = order.amountCents();
        this.paymentMethod = order.paymentMethod();
        this.recipient = order.recipient();
        this.region = order.region();
        this.lines.addAll(order.lines());
        this.status = ChargeStatus.NEW;
        this.createdAt = now;
    }

    /** The same key for as long as the outcome of an attempt is open: asking again then cannot pay twice. */
    public String key() {
        return getId() + "-" + attempts;
    }

    public void beginAttempt() {
        if (status == ChargeStatus.NEW || status == ChargeStatus.DECLINED) {
            attempts++;
            status = ChargeStatus.IN_PROGRESS;
        }
    }

    /** @param sentKey the attempt this answer belongs to; an answer to an older attempt changes nothing */
    public void answered(String sentKey, PaymentProvider.Answer answer, Instant now) {
        if (status.isFinal() || !key().equals(sentKey)) {
            return;
        }
        switch (answer.outcome()) {
            case SUCCEEDED -> {
                status = ChargeStatus.SUCCEEDED;
                paidAt = now;
                actionUrl = null;
            }
            case DECLINED -> {
                status = status == ChargeStatus.CLOSING ? ChargeStatus.CLOSED : ChargeStatus.DECLINED;
                actionUrl = null;
            }
            case ACTION_REQUIRED -> {
                if (status != ChargeStatus.CLOSING) {
                    status = ChargeStatus.ACTION_REQUIRED;
                    actionUrl = answer.actionUrl();
                }
            }
        }
    }

    public void useMethod(String paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public void close() {
        if (!status.isFinal()) {
            boolean nothingOpen = status == ChargeStatus.NEW || status == ChargeStatus.DECLINED;
            status = nothingOpen ? ChargeStatus.CLOSED : ChargeStatus.CLOSING;
        }
    }

    /** Takes as much of the wanted amounts as is still there. */
    public List<MoneyLine> reserveRefund(List<MoneyLine> wanted) {
        List<MoneyLine> granted = new ArrayList<>();
        for (MoneyLine line : wanted) {
            int amount = Math.min(line.amountCents(), amountCents - refundedCents);
            if (amount > 0) {
                refundedCents += amount;
                granted.add(new MoneyLine(line.description(), amount, line.taxPercent()));
            }
        }
        return granted;
    }

    public void releaseRefund(int cents) {
        refundedCents -= cents;
    }
}
