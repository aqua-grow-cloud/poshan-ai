package com.poshanai.profile;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.IngredientLookupService;
import com.poshanai.catalogue.RecipeBrowseService;
import com.poshanai.identity.AccountView;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.profile.internal.FoodProfile;
import com.poshanai.profile.internal.FoodProfileRepository;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A person's own food preferences. Every method works on the caller's profile only: the caller is the one id
 * the service takes, so nobody can name someone else's profile. Preferences are never logged.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class FoodProfileService {

    private static final int MIN_COOKING_MINUTES = 5;
    private static final int MAX_COOKING_MINUTES = 480;
    private static final int MAX_CUISINES = 20;
    private static final int MAX_EXCLUDED = 100;

    private final FoodProfileRepository foodProfileRepository;
    private final IngredientLookupService ingredientLookupService;
    private final RecipeBrowseService recipeBrowseService;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public FoodProfileView get(AccountView caller) {
        return foodProfileRepository.findByUserId(caller.id()).map(this::toView).orElseGet(FoodProfileView::defaults);
    }

    @Transactional
    public FoodProfileView save(AccountView caller, SaveFoodProfile request) {
        Integer minutes = checkedMinutes(request.maxCookingMinutes());
        Set<String> cuisines = checkedCuisines(request.cuisines());
        Set<UUID> excluded = checkedExclusions(request.excludedIngredientIds());

        var now = clock.instant();
        FoodProfile profile = foodProfileRepository
                .findByUserId(caller.id())
                .orElseGet(() -> FoodProfile.startedFor(caller.id(), now));
        profile.replaceWith(request.diet(), minutes, cuisines, excluded, now);
        FoodProfile saved = foodProfileRepository.save(profile);
        // The audit row says that preferences changed, never what they are.
        auditService.record(AuditAction.PROFILE_UPDATED, caller.id(), null, "food_profile", saved.getId(), Map.of());
        log.info("A food profile was saved");
        return toView(saved);
    }

    private static Integer checkedMinutes(Integer minutes) {
        if (minutes != null && (minutes < MIN_COOKING_MINUTES || minutes > MAX_COOKING_MINUTES)) {
            throw new InvalidInputException("Cooking time must be between " + MIN_COOKING_MINUTES + " and "
                    + MAX_COOKING_MINUTES + " minutes.");
        }
        return minutes;
    }

    /** Only cuisines that published recipes have, written the way the catalogue writes them. */
    private Set<String> checkedCuisines(List<String> requested) {
        Map<String, String> known = new LinkedHashMap<>();
        recipeBrowseService.cuisines().forEach(cuisine -> known.put(cuisine.toLowerCase(Locale.ROOT), cuisine));
        Set<String> chosen = new LinkedHashSet<>();
        for (String cuisine : requested == null ? List.<String>of() : requested) {
            String canonical =
                    cuisine == null ? null : known.get(cuisine.strip().toLowerCase(Locale.ROOT));
            if (canonical == null) {
                throw new InvalidInputException("One of the cuisines is not available.");
            }
            chosen.add(canonical);
        }
        if (chosen.size() > MAX_CUISINES) {
            throw new InvalidInputException("Choose at most " + MAX_CUISINES + " cuisines.");
        }
        return chosen;
    }

    private Set<UUID> checkedExclusions(List<UUID> requested) {
        Set<UUID> ids = new LinkedHashSet<>(requested == null ? List.of() : requested);
        if (ids.size() > MAX_EXCLUDED) {
            throw new InvalidInputException("Exclude at most " + MAX_EXCLUDED + " ingredients.");
        }
        if (!ingredientLookupService.publishedAmong(ids).containsAll(ids)) {
            throw new InvalidInputException("One of the ingredients is not available. Remove it and try again.");
        }
        return ids;
    }

    private FoodProfileView toView(FoodProfile profile) {
        return new FoodProfileView(
                profile.getDiet(),
                profile.getMaxCookingMinutes(),
                profile.getCuisines().stream().sorted().toList(),
                ingredientLookupService.namesOf(profile.getExcludedIngredientIds()));
    }
}
