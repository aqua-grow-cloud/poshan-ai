package com.poshanai.ordering.internal;

import com.poshanai.ordering.MealReason;
import com.poshanai.ordering.MealStatus;
import com.poshanai.ordering.WeekStatus;
import com.poshanai.payment.RefundService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Takes back weeks that will not be served, and the money for them. */
@Component
@RequiredArgsConstructor
public class WeekRelease {

    private final ServiceWeekRepository serviceWeekRepository;
    private final CustomerMealRepository customerMealRepository;
    private final RefundService refundService;

    /** An open week: nothing has been cooked. An unpaid one disappears, a paid one is refunded in full. */
    public void releaseOpen(ServiceWeek week, String reason) {
        if (week.getStatus() != WeekStatus.OPEN) {
            return;
        }
        List<CustomerMeal> meals =
                customerMealRepository.findByServiceWeekIdOrderByServiceDateAscCategoryAscPortionNoAsc(week.getId());
        if (!week.isPrepaid()) {
            customerMealRepository.deleteByServiceWeekId(week.getId());
            serviceWeekRepository.delete(week);
            return;
        }
        refundService.giveBack(
                week.getChargeId(), week.getId(), reason, WeekPlanner.bill(meals, week.getDeliveryFeeCents()));
        meals.stream()
                .filter(meal -> meal.getStatus() == MealStatus.SCHEDULED)
                .forEach(meal -> meal.stop(MealStatus.CANCELLED, MealReason.ENDED));
        week.cancel();
    }
}
