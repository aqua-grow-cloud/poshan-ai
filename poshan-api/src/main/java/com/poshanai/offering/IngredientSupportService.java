package com.poshanai.offering;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.IngredientLookupService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.offering.internal.IngredientRequest;
import com.poshanai.offering.internal.IngredientRequestRepository;
import com.poshanai.offering.internal.IngredientUnits;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What authors need from the shared ingredient catalogue: weights of household measures, and missing ingredients. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class IngredientSupportService {

    private final IngredientUnits ingredientUnits;
    private final IngredientRequestRepository ingredientRequestRepository;
    private final IngredientLookupService ingredientLookupService;
    private final AuthorAccessService authorAccessService;
    private final StaffAccessService staffAccessService;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional
    public void setWeight(AccountView caller, UUID ingredientId, QuantityUnit unit, BigDecimal grams) {
        staffAccessService.require(caller, StaffPermission.CONTENT_REVIEW);
        if (unit == QuantityUnit.GRAM) {
            throw new InvalidInputException("A gram weighs a gram.");
        }
        requireIngredient(ingredientId);
        ingredientUnits.set(ingredientId, unit, grams);
        auditService.record(
                AuditAction.INGREDIENT_UNIT_SET,
                caller.id(),
                null,
                "ingredient",
                ingredientId,
                Map.of("unit", unit.name(), "grams", grams.toPlainString()));
    }

    @Transactional
    public IngredientRequestView request(AccountView caller, UUID organisationId, String name, String note) {
        authorAccessService.requireAuthor(caller, organisationId);
        return toView(ingredientRequestRepository.save(new IngredientRequest(
                organisationId, name.strip(), note == null ? "" : note.strip(), clock.instant())));
    }

    @Transactional(readOnly = true)
    public List<IngredientRequestView> mine(AccountView caller, UUID organisationId) {
        authorAccessService.requireAuthor(caller, organisationId);
        return ingredientRequestRepository.findByOrganisationIdOrderByCreatedAtDesc(organisationId).stream()
                .map(IngredientSupportService::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<IngredientRequestView> open(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.CONTENT_REVIEW);
        return ingredientRequestRepository.findByStatusOrderByCreatedAt(RequestStatus.OPEN).stream()
                .map(IngredientSupportService::toView)
                .toList();
    }

    /** @param ingredientId the ingredient that answers the request, or null to refuse it */
    @Transactional
    public IngredientRequestView answer(AccountView caller, UUID requestId, UUID ingredientId, String answer) {
        staffAccessService.require(caller, StaffPermission.CONTENT_REVIEW);
        IngredientRequest request = ingredientRequestRepository
                .findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("This request does not exist."));
        if (ingredientId != null) {
            requireIngredient(ingredientId);
        }
        request.answer(ingredientId, answer.strip());
        auditService.record(
                AuditAction.INGREDIENT_REQUEST_DECIDED,
                caller.id(),
                null,
                "ingredient_request",
                requestId,
                Map.of("status", request.getStatus().name()));
        return toView(request);
    }

    private void requireIngredient(UUID ingredientId) {
        if (ingredientLookupService.namesOf(List.of(ingredientId)).isEmpty()) {
            throw new ResourceNotFoundException("This ingredient does not exist.");
        }
    }

    private static IngredientRequestView toView(IngredientRequest request) {
        return new IngredientRequestView(
                request.getId(),
                request.getName(),
                request.getNote(),
                request.getStatus(),
                request.getIngredientId(),
                request.getAnswer());
    }
}
