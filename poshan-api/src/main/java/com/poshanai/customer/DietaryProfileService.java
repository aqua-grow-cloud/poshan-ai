package com.poshanai.customer;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.IngredientLookupService;
import com.poshanai.customer.internal.DietaryWishes;
import com.poshanai.customer.internal.DietaryWishesRepository;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.ConsentService;
import com.poshanai.identity.UserAccountService;
import com.poshanai.platform.Ids;
import com.poshanai.platform.InvalidInputException;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What a customer wants to eat. Kept apart from allergies, of which nothing but their absence is stored (BR-41). */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class DietaryProfileService {

    private final DietaryWishesRepository dietaryWishesRepository;
    private final IngredientLookupService ingredientLookupService;
    private final ConsentService consentService;
    private final UserAccountService userAccountService;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional(readOnly = true)
    public DietaryProfile mine(AccountView caller) {
        return of(caller.id());
    }

    /** For the modules that offer and plan this customer's meals. */
    @Transactional(readOnly = true)
    public DietaryProfile of(UUID userId) {
        boolean confirmed = consentService.hasNoAllergyDeclaration(userId);
        return dietaryWishesRepository
                .findByUserId(userId)
                .map(wishes -> new DietaryProfile(
                        wishes.getDiet(),
                        ingredientLookupService.namesOf(wishes.getExcludedIngredientIds()),
                        Set.copyOf(wishes.getCuisines()),
                        Set.copyOf(wishes.getGoals()),
                        confirmed))
                .orElseGet(() -> new DietaryProfile(null, List.of(), Set.of(), Set.of(), confirmed));
    }

    @Transactional(readOnly = true)
    public boolean isSaved(UUID userId) {
        return dietaryWishesRepository.findByUserId(userId).isPresent();
    }

    @Transactional
    public DietaryProfile save(
            AccountView caller, DietTag diet, Set<UUID> excluded, Set<String> cuisines, Set<NutritionGoal> goals) {
        userAccountService.requireVerifiedEmail(caller.id());
        DietaryWishes wishes =
                dietaryWishesRepository.findByUserId(caller.id()).orElseGet(() -> new DietaryWishes(caller.id()));
        // What was excluded once stays valid even if the ingredient has left the catalogue since.
        Set<UUID> added = new HashSet<>(excluded);
        added.removeAll(wishes.getExcludedIngredientIds());
        if (!ingredientLookupService.publishedAmong(added).containsAll(added)) {
            throw new InvalidInputException("At least one of these ingredients is not in the catalogue.");
        }
        wishes.write(diet, excluded, cuisines, goals, clock.instant());
        dietaryWishesRepository.save(wishes);
        auditService.record(
                AuditAction.DIETARY_PROFILE_SAVED, caller.id(), null, "user_account", caller.id(), Map.of());
        applicationEventPublisher.publishEvent(new DietaryProfileChanged(Ids.newId(), caller.id()));
        return of(caller.id());
    }

    /** Takes the no-allergy confirmation back. Whoever plans or delivers meals stops at once. */
    @Transactional
    public void reportAllergy(AccountView caller) {
        consentService.withdrawNoAllergyDeclaration(caller.id());
        applicationEventPublisher.publishEvent(new AllergyReported(Ids.newId(), caller.id()));
    }
}
