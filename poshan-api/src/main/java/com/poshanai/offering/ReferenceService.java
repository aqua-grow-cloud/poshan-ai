package com.poshanai.offering;

import com.poshanai.identity.AccountView;
import com.poshanai.offering.internal.Reference;
import com.poshanai.offering.internal.ReferenceRepository;
import com.poshanai.partner.NutritionistDirectoryService;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Links to other people's public work, shared for learning. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class ReferenceService {

    private final ReferenceRepository referenceRepository;
    private final AuthorAccessService authorAccessService;
    private final NutritionistDirectoryService nutritionistDirectoryService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<ReferenceView> mine(AccountView caller, UUID organisationId) {
        authorAccessService.requireAuthor(caller, organisationId);
        return referenceRepository.findByOrganisationIdOrderByTitle(organisationId).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional
    public ReferenceView create(AccountView caller, UUID organisationId, ReferenceInput input) {
        authorAccessService.requireAuthor(caller, organisationId);
        requireWebAddress(input.link());
        return toView(referenceRepository.save(new Reference(organisationId, input, clock.instant())));
    }

    @Transactional
    public ReferenceView edit(AccountView caller, UUID referenceId, ReferenceInput input) {
        Reference reference = referenceRepository
                .findById(referenceId)
                .orElseThrow(() -> new ResourceNotFoundException("This reference does not exist."));
        authorAccessService.requireAuthor(caller, reference.getOrganisationId());
        requireWebAddress(input.link());
        reference.edit(input, clock.instant());
        return toView(reference);
    }

    @Transactional(readOnly = true)
    List<ReferenceView> published() {
        return referenceRepository.findWithStatus(ContentStatus.PUBLISHED).stream()
                .map(this::toView)
                .toList();
    }

    ReferenceView toView(Reference reference) {
        return new ReferenceView(
                reference.getId(),
                reference.getReview().getStatus(),
                reference.getTitle(),
                reference.getCreator(),
                reference.getLink(),
                reference.getDescription(),
                true,
                nutritionistDirectoryService.of(reference.getOrganisationId()));
    }

    /** Anything but http(s) could run as code when somebody clicks it. */
    static void requireWebAddress(String link) {
        try {
            URI address = new URI(link.strip());
            if (address.getHost() != null && List.of("http", "https").contains(address.getScheme())) {
                return;
            }
        } catch (URISyntaxException malformed) {
            // refused below
        }
        throw new InvalidInputException("This is not a web address.");
    }
}
