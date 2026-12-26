package com.poshanai.ordering;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.ordering.internal.PaymentExceptionLog;
import com.poshanai.ordering.internal.ServiceWeek;
import com.poshanai.ordering.internal.ServiceWeekRepository;
import com.poshanai.ordering.internal.WeekPayment;
import com.poshanai.payment.ChargeService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Weeks whose payment nobody can tell the outcome of, because the provider does not answer. A person decides. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class PaymentExceptionService {

    private final ServiceWeekRepository serviceWeekRepository;
    private final WeekPayment weekPayment;
    private final ChargeService chargeService;
    private final WeekClock weekClock;
    private final CoverageService coverageService;
    private final StaffAccessService staffAccessService;
    private final PaymentExceptionLog paymentExceptionLog;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<OpenPaymentView> undecided(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        return serviceWeekRepository.findByStatusOrderByWeek(WeekStatus.LOCKED).stream()
                .map(week -> new OpenPaymentView(
                        week.getId(),
                        coverageService.marketOf(week.getAreaId()),
                        week.getWeek(),
                        chargeService.view(week.getChargeId()).amountCents(),
                        weekClock.deadline(BusinessParameter.PAYMENT_RETRY_END, week.getAreaId(), week.getWeek())))
                .filter(payment -> !clock.instant().isBefore(payment.retriesEndAt()))
                .toList();
    }

    @Transactional(propagation = Propagation.NEVER)
    public void giveUp(AccountView caller, UUID serviceWeekId) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        ServiceWeek week = serviceWeekRepository
                .findById(serviceWeekId)
                .orElseThrow(() -> new ResourceNotFoundException("This week does not exist."));
        if (week.getStatus() != WeekStatus.LOCKED) {
            throw new BusinessRuleViolationException("The payment of this week is not open.");
        }
        paymentExceptionLog.givenUp(caller.id(), week.getUserId(), serviceWeekId);
        weekPayment.giveUp(week);
    }
}
