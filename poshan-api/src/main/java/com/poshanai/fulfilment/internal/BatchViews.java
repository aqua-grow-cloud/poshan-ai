package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.BatchStatus;
import com.poshanai.fulfilment.KitchenBatchView;
import com.poshanai.fulfilment.LotView;
import com.poshanai.fulfilment.NeedView;
import com.poshanai.offering.CookingSheet;
import com.poshanai.partner.KitchenService;
import com.poshanai.payment.PartnerRateService;
import com.poshanai.payment.RateKind;
import com.poshanai.servicearea.DeliveryWindow;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BatchViews {

    private final BatchSheets batchSheets;
    private final BatchMealRepository batchMealRepository;
    private final BatchLotRepository batchLotRepository;
    private final KitchenService kitchenService;
    private final PartnerRateService partnerRateService;
    private final SettingsService settingsService;
    private final FulfilmentClock fulfilmentClock;
    private final WeekClock weekClock;

    public KitchenBatchView of(Batch batch) {
        CookingSheet sheet = batchSheets.of(batch);
        return new KitchenBatchView(
                batch.getId(),
                batch.getName(),
                batch.getCategory(),
                batch.getServiceDate(),
                batch.getProductionDate(),
                readyBy(batch),
                batch.getPortions(),
                batch.getStatus(),
                batch.getRespondBy(),
                batch.getPayCents() == null ? payToday(batch).orElse(null) : batch.getPayCents(),
                batch.getHeldBy() != null,
                batch.getChangeNote(),
                sheet.allergens(),
                sheet.portionG(),
                sheet.packaging(),
                sheet.steps(),
                sheet.minCoreCelsius(),
                sheet.maxStorageCelsius(),
                needs(batch, sheet),
                batchLotRepository.findByBatchIdInOrderByRecordedAt(List.of(batch.getId())).stream()
                        .map(lot -> new LotView(lot.getIngredientId(), lot.getSupplier(), lot.getLotNo()))
                        .toList(),
                batch.getCoreCelsius(),
                batch.getChilledCelsius(),
                batch.getStatus() == BatchStatus.IN_PREPARATION
                        ? BatchSheets.temperatureProblem(sheet, batch.getCoreCelsius(), batch.getChilledCelsius())
                                .orElse(null)
                        : null);
    }

    public Optional<Integer> payToday(Batch batch) {
        UUID organisation =
                kitchenService.find(batch.getKitchenId()).orElseThrow().organisationId();
        return partnerRateService.on(organisation, RateKind.PORTION_COOKED, weekClock.today(batch.getAreaId()));
    }

    /** The first window that needs any of these portions. */
    public Instant readyBy(Batch batch) {
        return batchMealRepository.findByBatchIdInAndActiveTrueOrderByCustomerMealId(List.of(batch.getId())).stream()
                .map(BatchMeal::getWindow)
                .distinct()
                .map(window -> fulfilmentClock.pickupAt(batch.getAreaId(), window, batch.getServiceDate()))
                .min(Comparator.naturalOrder())
                .orElseGet(() -> fulfilmentClock.pickupAt(
                        batch.getAreaId(), DeliveryWindow.EVENING_BEFORE, batch.getServiceDate()));
    }

    public List<NeedView> needs(Batch batch, CookingSheet sheet) {
        BigDecimal portions = BigDecimal.valueOf(batch.getPortions());
        BigDecimal waste = BigDecimal.valueOf(100L
                        + settingsService.number(
                                BusinessParameter.WASTE_PERCENT, batch.getAreaId(), batch.getProductionDate()))
                .movePointLeft(2);
        return sheet.needs().stream()
                .map(need -> {
                    BigDecimal grams = need.gramsPerPortion().multiply(portions);
                    return new NeedView(
                            need.ingredientId(), need.name(), roundUp(grams), roundUp(grams.multiply(waste)));
                })
                .toList();
    }

    /** Whole grams, without counting the tiny error of a division as another gram. */
    private static int roundUp(BigDecimal grams) {
        return grams.setScale(6, RoundingMode.HALF_UP)
                .setScale(0, RoundingMode.CEILING)
                .intValueExact();
    }
}
