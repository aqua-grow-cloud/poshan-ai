package com.poshanai.fulfilment.internal;

import com.poshanai.customer.AddressStore;
import com.poshanai.fulfilment.BoxStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Puts portions into boxes when a kitchen accepts them, and takes them out when they are not coming. */
@Component
@RequiredArgsConstructor
public class Boxes {

    private static final int CODE_LENGTH = 8;

    private final BoxRepository boxRepository;
    private final BoxMealRepository boxMealRepository;
    private final AddressStore addressStore;
    private final Deliveries deliveries;

    public void place(Batch batch, List<BatchMeal> meals) {
        for (BatchMeal meal : meals) {
            Box box = boxRepository
                    .findByKitchenIdAndUserIdAndServiceDateAndWindowAndStatus(
                            batch.getKitchenId(),
                            meal.getUserId(),
                            batch.getServiceDate(),
                            meal.getWindow(),
                            BoxStatus.OPEN)
                    .orElseGet(() -> boxRepository.save(new Box(
                            CodeGenerator.code(CODE_LENGTH),
                            batch,
                            meal,
                            firstName(meal.getUserId(), batch.getWeek()))));
            boxMealRepository.save(new BoxMeal(
                    box.getId(),
                    meal.getCustomerMealId(),
                    batch.getId(),
                    box.getCode() + "-" + (boxMealRepository.countByBoxId(box.getId()) + 1)));
        }
    }

    /** A box that becomes empty is cancelled. One that is packed must be opened and checked before it leaves. */
    public void withdraw(Collection<UUID> customerMealIds) {
        if (customerMealIds.isEmpty()) {
            return;
        }
        List<BoxMeal> inBoxes = boxMealRepository.findByCustomerMealIdInAndRemovedFalse(customerMealIds);
        Map<UUID, Box> boxes =
                boxRepository
                        .findAllForUpdate(inBoxes.stream()
                                .map(BoxMeal::getBoxId)
                                .distinct()
                                .toList())
                        .stream()
                        .collect(Collectors.toMap(Box::getId, Function.identity()));
        for (BoxMeal meal : inBoxes) {
            meal.remove();
            if (meal.getPackedAt() != null) {
                boxes.get(meal.getBoxId()).mustBeChecked(true);
            }
        }
        boxMealRepository.flush();
        List<Box> empty = boxes.values().stream()
                .filter(box -> boxMealRepository
                        .findByBoxIdInAndRemovedFalseOrderByCode(List.of(box.getId()))
                        .isEmpty())
                .filter(box -> box.getStatus() != BoxStatus.HANDED_OVER)
                .toList();
        empty.forEach(Box::cancel);
        deliveries.boxesCancelled(empty.stream().map(Box::getId).toList());
    }

    /** Kitchens see only the first name (BR-40). */
    private String firstName(UUID userId, LocalDate week) {
        return addressStore
                .forWeek(userId, week)
                .map(address -> address.recipientName().strip().split("\\s+")[0])
                .orElse("");
    }
}
