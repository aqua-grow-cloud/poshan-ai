package com.poshanai.ordering;

import com.poshanai.identity.AccountView;
import com.poshanai.ordering.internal.Checkout;
import com.poshanai.ordering.internal.ServiceWeek;
import com.poshanai.ordering.internal.ServiceWeekRepository;
import com.poshanai.ordering.internal.Subscription;
import com.poshanai.ordering.internal.SubscriptionChanges;
import com.poshanai.ordering.internal.SubscriptionRepository;
import com.poshanai.ordering.internal.SubscriptionViews;
import com.poshanai.ordering.internal.WeekPayment;
import com.poshanai.payment.ChargeService;
import com.poshanai.payment.ChargeStatus;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Subscribing, paying, pausing and cancelling, for the customer who is signed in. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class SubscriptionService {

    private final SubscriptionRepository subscriptionRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final Checkout checkout;
    private final SubscriptionChanges subscriptionChanges;
    private final WeekPayment weekPayment;
    private final SubscriptionViews subscriptionViews;
    private final ChargeService chargeService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public CheckoutPreview preview(AccountView caller, CheckoutRequest request) {
        return checkout.preview(caller.id(), request);
    }

    @Transactional(readOnly = true)
    public List<LocalDate> startWeeks(AccountView caller) {
        return checkout.startWeeks(caller.id());
    }

    /** Not one transaction: the order is stored first, then the provider is asked, then the answer is stored. */
    @Transactional(propagation = Propagation.NEVER)
    public SubscriptionView subscribe(
            AccountView caller,
            CheckoutRequest request,
            int shownTotalCents,
            String paymentMethod,
            String acceptedTerms) {
        UUID id = checkout.create(caller.id(), request, shownTotalCents, paymentMethod, acceptedTerms);
        return payFirstWeek(id);
    }

    /**
     * Pays what is open: the first week, or a week whose payment was refused.
     *
     * @param paymentMethod another card, or null to try again or to check a payment confirmed with the bank
     */
    @Transactional(propagation = Propagation.NEVER)
    public SubscriptionView pay(AccountView caller, UUID subscriptionId, String paymentMethod) {
        Subscription subscription = own(caller, subscriptionId);
        if (subscription.getStatus() == SubscriptionStatus.PENDING_PAYMENT) {
            if (!clock.instant().isBefore(subscription.getExpiresAt())) {
                throw new BusinessRuleViolationException("The time to pay is over. Please order again.");
            }
            if (paymentMethod != null) {
                chargeService.changeMethod(checkout.firstCharge(subscriptionId), paymentMethod);
                subscriptionChanges.useMethod(caller.id(), subscriptionId, paymentMethod);
            }
            return payFirstWeek(subscriptionId);
        }
        if (paymentMethod != null) {
            subscriptionChanges.useMethod(caller.id(), subscriptionId, paymentMethod);
        }
        for (ServiceWeek week : serviceWeekRepository.findBySubscriptionIdOrderByWeek(subscriptionId)) {
            if (week.getStatus() == WeekStatus.LOCKED) {
                if (paymentMethod != null) {
                    chargeService.changeMethod(week.getChargeId(), paymentMethod);
                }
                weekPayment.collectNow(week);
            }
        }
        return subscriptionViews.of(subscriptionId);
    }

    @Transactional(readOnly = true)
    public List<SubscriptionView> mine(AccountView caller) {
        return subscriptionRepository.findByUserIdOrderByCreatedAtDesc(caller.id()).stream()
                .map(subscriptionViews::of)
                .toList();
    }

    @Transactional
    public SubscriptionView pause(AccountView caller, UUID subscriptionId, LocalDate from, LocalDate until) {
        own(caller, subscriptionId);
        return subscriptionViews.of(subscriptionChanges.pause(subscriptionId, from, until));
    }

    @Transactional
    public SubscriptionView resume(AccountView caller, UUID subscriptionId) {
        own(caller, subscriptionId);
        return subscriptionViews.of(subscriptionChanges.resume(subscriptionId));
    }

    @Transactional
    public SubscriptionView cancel(AccountView caller, UUID subscriptionId) {
        own(caller, subscriptionId);
        return subscriptionViews.of(subscriptionChanges.cancel(subscriptionId, clock.instant(), EndCause.CUSTOMER));
    }

    private SubscriptionView payFirstWeek(UUID subscriptionId) {
        if (chargeService.collect(checkout.firstCharge(subscriptionId)) == ChargeStatus.SUCCEEDED) {
            checkout.activate(subscriptionId);
        }
        return subscriptionViews.of(subscriptionId);
    }

    private Subscription own(AccountView caller, UUID subscriptionId) {
        return subscriptionRepository
                .findById(subscriptionId)
                .filter(subscription -> subscription.getUserId().equals(caller.id()))
                .orElseThrow(() -> new ResourceNotFoundException("This subscription does not exist."));
    }
}
