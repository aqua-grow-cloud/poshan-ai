package com.poshanai.servicearea;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.servicearea.internal.Area;
import com.poshanai.servicearea.internal.AreaRepository;
import com.poshanai.servicearea.internal.OpeningRequests;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Whether we deliver to a postcode. Needs no account. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class CoverageService {

    private static final Pattern POSTCODE = Pattern.compile("\\d{5}");

    private final AreaRepository areaRepository;
    private final OpeningRequests openingRequests;
    private final UserAccountService userAccountService;

    /** A question from a person: a postcode without service is counted, without anything about who asked. */
    @Transactional
    public CoverageView ask(String postcode) {
        CoverageView coverage = check(postcode);
        if (!coverage.covered()) {
            openingRequests.count(coverage.postcode());
        }
        return coverage;
    }

    @Transactional(readOnly = true)
    public CoverageView check(String postcode) {
        String clean = postcode.strip();
        if (!POSTCODE.matcher(clean).matches()) {
            throw new InvalidInputException("A postcode has five digits.");
        }
        return areaRepository
                .findByPostcode(clean)
                .filter(area -> area.getStatus() == AreaStatus.OPEN)
                .map(area -> new CoverageView(clean, true, area.getId()))
                .orElseGet(() -> new CoverageView(clean, false, null));
    }

    /** The area a postcode belongs to, whether it is open or not. */
    @Transactional(readOnly = true)
    public Optional<UUID> areaOf(String postcode) {
        return areaRepository.findByPostcode(postcode).map(Area::getId);
    }

    /** For partners choosing where they work: every area that is not closed. */
    @Transactional(readOnly = true)
    public List<AreaView> areasForPartners() {
        return areaRepository.findAllByOrderByName().stream()
                .filter(area -> area.getStatus() != AreaStatus.CLOSED)
                .map(AreaAdministrationService::toView)
                .toList();
    }

    @Transactional
    public void tellMeWhenOpen(AccountView caller, String postcode) {
        userAccountService.requireVerifiedEmail(caller.id());
        CoverageView coverage = check(postcode);
        if (coverage.covered()) {
            throw new BusinessRuleViolationException("We already deliver to this postcode.");
        }
        openingRequests.remember(caller.id(), coverage.postcode());
    }

    /** Who asked to be told when this area opens. */
    @Transactional(readOnly = true)
    public List<UUID> waitingFor(UUID areaId) {
        return openingRequests.waitingIn(areaId);
    }
}
