package com.poshanai.ordering;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.ordering.internal.CustomerMeal;
import com.poshanai.ordering.internal.CustomerMealRepository;
import com.poshanai.ordering.internal.MealProblem;
import com.poshanai.ordering.internal.MealProblemRepository;
import com.poshanai.ordering.internal.ServiceWeek;
import com.poshanai.ordering.internal.ServiceWeekRepository;
import com.poshanai.payment.MoneyLine;
import com.poshanai.payment.RefundService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.platform.UploadedFiles;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Something was wrong with a delivered meal. Support decides how much of the price goes back. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class MealProblemService {

    private final MealProblemRepository mealProblemRepository;
    private final CustomerMealRepository customerMealRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final RefundService refundService;
    private final StaffAccessService staffAccessService;
    private final SettingsService settingsService;
    private final WeekClock weekClock;
    private final CoverageService coverageService;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional
    public MealProblemView report(AccountView caller, UUID mealId, String description, ProblemPhoto photo) {
        CustomerMeal meal = customerMealRepository
                .findById(mealId)
                .filter(found -> found.getUserId().equals(caller.id()))
                .orElseThrow(() -> new ResourceNotFoundException("This meal does not exist."));
        if (meal.getStatus() != MealStatus.DELIVERED) {
            throw new BusinessRuleViolationException("A problem can be reported after the meal was delivered.");
        }
        ServiceWeek week =
                serviceWeekRepository.findById(meal.getServiceWeekId()).orElseThrow();
        int hours = settingsService.number(
                BusinessParameter.PROBLEM_REPORT_HOURS, week.getAreaId(), weekClock.today(week.getAreaId()));
        if (clock.instant().isAfter(meal.getDeliveredAt().plus(Duration.ofHours(hours)))) {
            throw new BusinessRuleViolationException(
                    "Problems can be reported within " + hours + " hours after the delivery.");
        }
        if (mealProblemRepository.existsByCustomerMealId(mealId)) {
            throw new BusinessRuleViolationException("You have already reported a problem with this meal.");
        }
        if (photo != null) {
            UploadedFiles.check(photo.contentType(), photo.content());
        }
        return toView(mealProblemRepository.save(new MealProblem(
                meal,
                description.strip(),
                photo == null ? null : photo.content(),
                photo == null ? null : photo.contentType(),
                clock.instant())));
    }

    @Transactional(readOnly = true)
    public List<MealProblemView> mine(AccountView caller) {
        return mealProblemRepository.findByUserIdOrderByCreatedAtDesc(caller.id()).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MealProblemView> open(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.SUPPORT);
        return mealProblemRepository.findByStatusOrderByCreatedAt(ProblemStatus.OPEN).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProblemPhoto photo(AccountView caller, UUID problemId) {
        staffAccessService.require(caller, StaffPermission.SUPPORT);
        MealProblem problem = find(problemId);
        if (problem.getPhoto() == null) {
            throw new ResourceNotFoundException("There is no photo.");
        }
        return new ProblemPhoto(problem.getPhotoType(), problem.getPhoto());
    }

    @Transactional
    public MealProblemView decide(AccountView caller, UUID problemId, int refundPercent, String answer) {
        staffAccessService.require(caller, StaffPermission.SUPPORT);
        MealProblem problem = find(problemId);
        problem.decide(refundPercent, answer.strip(), caller.id());
        CustomerMeal meal =
                customerMealRepository.findById(problem.getCustomerMealId()).orElseThrow();
        ServiceWeek week =
                serviceWeekRepository.findById(meal.getServiceWeekId()).orElseThrow();
        int amount = Math.ceilDiv(meal.getPriceCents() * refundPercent, 100);
        if (amount > 0) {
            int limit = settingsService.number(
                    BusinessParameter.REFUND_SECOND_APPROVAL_CENTS,
                    week.getAreaId(),
                    weekClock.today(week.getAreaId()));
            refundService.giveBackByStaff(
                    week.getChargeId(),
                    meal.getId(),
                    "Problem with " + meal.getName() + ", " + meal.getServiceDate(),
                    List.of(new MoneyLine(
                            "Problem with " + meal.getName() + ", " + meal.getServiceDate(),
                            amount,
                            meal.getTaxPercent())),
                    caller.id(),
                    amount > limit);
        }
        auditService.record(
                AuditAction.MEAL_PROBLEM_DECIDED,
                caller.id(),
                problem.getUserId(),
                "meal_problem",
                problemId,
                Map.of("refundPercent", String.valueOf(refundPercent)));
        applicationEventPublisher.publishEvent(new MealProblemDecided(
                Ids.newId(),
                problem.getUserId(),
                coverageService.marketOf(week.getAreaId()),
                meal.getName(),
                amount,
                answer.strip()));
        return toView(problem);
    }

    private MealProblem find(UUID problemId) {
        return mealProblemRepository
                .findById(problemId)
                .orElseThrow(() -> new ResourceNotFoundException("This report does not exist."));
    }

    private MealProblemView toView(MealProblem problem) {
        return new MealProblemView(
                problem.getId(),
                problem.getCustomerMealId(),
                customerMealRepository
                        .findById(problem.getCustomerMealId())
                        .map(meal -> meal.getName() + ", " + meal.getServiceDate())
                        .orElse(""),
                problem.getDescription(),
                problem.getPhoto() != null,
                problem.getStatus(),
                problem.getRefundPercent(),
                problem.getAnswer(),
                problem.getCreatedAt());
    }
}
