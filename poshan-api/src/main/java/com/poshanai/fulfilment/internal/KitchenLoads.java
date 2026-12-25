package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.BatchStatus;
import com.poshanai.offering.MealCategory;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.KitchenView;
import com.poshanai.partner.PartnerEligibilityService;
import com.poshanai.payment.PartnerRateService;
import com.poshanai.payment.RateKind;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class KitchenLoads {

    private final KitchenService kitchenService;
    private final KitchenSetupRepository kitchenSetupRepository;
    private final BatchRepository batchRepository;
    private final PartnerEligibilityService partnerEligibilityService;
    private final PartnerRateService partnerRateService;
    private final SettingsService settingsService;
    private final WeekClock weekClock;

    /** Keeps everybody else from giving work to the kitchens of this area until the transaction ends. */
    public void lockArea(UUID areaId) {
        kitchenSetupRepository.findAllForUpdate(
                kitchenService.inArea(areaId).stream().map(KitchenView::id).toList());
    }

    public List<KitchenLoad> inArea(UUID areaId, LocalDate productionDate) {
        List<KitchenView> kitchens = kitchenService.inArea(areaId);
        Map<UUID, KitchenSetup> setups =
                kitchenSetupRepository
                        .findByIdIn(kitchens.stream().map(KitchenView::id).toList())
                        .stream()
                        .collect(Collectors.toMap(KitchenSetup::getId, Function.identity()));
        return kitchens.stream()
                .map(kitchen -> load(kitchen, setups.get(kitchen.id()), productionDate))
                .toList();
    }

    public KitchenLoad of(UUID kitchenId, LocalDate productionDate) {
        return load(
                kitchenService.find(kitchenId).orElseThrow(),
                kitchenSetupRepository.findById(kitchenId).orElse(null),
                productionDate);
    }

    private KitchenLoad load(KitchenView kitchen, KitchenSetup setup, LocalDate day) {
        Map<MealCategory, Integer> used = new EnumMap<>(MealCategory.class);
        batchRepository
                .sumPortions(kitchen.id(), day, BatchStatus.TAKING_CAPACITY)
                .forEach(row -> used.put((MealCategory) row[0], ((Number) row[1]).intValue()));
        return new KitchenLoad(
                kitchen,
                setup,
                partnerEligibilityService.kitchenMayWork(kitchen.id(), day),
                partnerRateService
                        .on(kitchen.organisationId(), RateKind.PORTION_COOKED, weekClock.today(kitchen.areaId()))
                        .isPresent(),
                settingsService.number(BusinessParameter.CAPACITY_BUFFER_PERCENT, kitchen.areaId(), day),
                day,
                used);
    }
}
