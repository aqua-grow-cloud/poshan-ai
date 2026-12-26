package com.poshanai.settings.internal;

import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.ChangeStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ParameterChangeRepository extends Repository<ParameterChange, UUID> {

    ParameterChange save(ParameterChange change);

    Optional<ParameterChange> findById(UUID id);

    List<ParameterChange> findByParameterAndStatusOrderByEffectiveFromDescDecidedAtDesc(
            BusinessParameter parameter, ChangeStatus status);

    List<ParameterChange> findByParameterInAndStatusOrderByEffectiveFromDescDecidedAtDesc(
            Collection<BusinessParameter> parameters, ChangeStatus status);

    List<ParameterChange> findByParameterOrderByProposedAtDesc(BusinessParameter parameter);

    List<ParameterChange> findByStatusOrderByProposedAt(ChangeStatus status);
}
