package com.poshanai.settings;

import com.poshanai.settings.internal.ParameterChangeRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The value of a business parameter on a given day, for the modules that apply it. */
@Service
@EnableConfigurationProperties(MarketParameters.class)
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class SettingsService {

    private final ParameterChangeRepository parameterChangeRepository;
    private final MarketParameters marketParameters;
    private final AreaMarkets areaMarkets;

    @Transactional(readOnly = true)
    public String value(BusinessParameter parameter, UUID areaId, LocalDate on) {
        return value(parameter, new ParameterScope(areaMarkets.of(areaId), areaId), on);
    }

    String value(BusinessParameter parameter, ParameterScope scope, LocalDate on) {
        return scope.valueFrom(
                        parameterChangeRepository.findByParameterAndStatusOrderByEffectiveFromDescDecidedAtDesc(
                                parameter, ChangeStatus.APPROVED),
                        on)
                .orElseGet(() -> marketParameters.startOf(parameter, scope.market()));
    }

    @Transactional(readOnly = true)
    public int number(BusinessParameter parameter, UUID areaId, LocalDate on) {
        return Integer.parseInt(value(parameter, areaId, on));
    }

    @Transactional(readOnly = true)
    public WeekMoment weekMoment(BusinessParameter parameter, UUID areaId, LocalDate on) {
        return WeekMoment.parse(value(parameter, areaId, on));
    }

    @Transactional(readOnly = true)
    public LocalTime time(BusinessParameter parameter, UUID areaId, LocalDate on) {
        return LocalTime.parse(value(parameter, areaId, on));
    }

    @Transactional(readOnly = true)
    public TimeRange timeRange(BusinessParameter parameter, UUID areaId, LocalDate on) {
        return TimeRange.parse(value(parameter, areaId, on));
    }
}
