package com.poshanai.settings;

import com.poshanai.settings.internal.ParameterChange;
import com.poshanai.settings.internal.ParameterChangeRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The value of a business parameter on a given day, for the modules that apply it. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class SettingsService {

    private final ParameterChangeRepository parameterChangeRepository;

    /** An area's own value wins over the general one, whichever was approved later. */
    @Transactional(readOnly = true)
    public String value(BusinessParameter parameter, UUID areaId, LocalDate on) {
        List<ParameterChange> started = parameterChangeRepository
                .findByParameterAndStatusOrderByEffectiveFromDescDecidedAtDesc(parameter, ChangeStatus.APPROVED)
                .stream()
                .filter(change -> !change.getEffectiveFrom().isAfter(on))
                .toList();
        return started.stream()
                .filter(change -> areaId != null && areaId.equals(change.getAreaId()))
                .findFirst()
                .or(() -> started.stream()
                        .filter(change -> change.getAreaId() == null)
                        .findFirst())
                .map(ParameterChange::getValue)
                .orElse(parameter.defaultValue());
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
