package com.poshanai.family;

import com.poshanai.family.internal.FamilyGroupRepository;
import com.poshanai.family.internal.FamilyInvitation;
import com.poshanai.family.internal.FamilyInvitationRepository;
import com.poshanai.family.internal.InvitationTokens;
import com.poshanai.identity.ConsentTexts;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Looks at a join link from the outside: what is it, and can it still be used? Changes nothing. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class JoinLinkService {

    private final FamilyInvitationRepository familyInvitationRepository;
    private final FamilyGroupRepository familyGroupRepository;
    private final InvitationTokens invitationTokens;
    private final Clock clock;

    @Transactional(readOnly = true)
    public JoinPreviewView preview(String token) {
        Instant now = clock.instant();
        return familyInvitationRepository
                .findByTokenHash(invitationTokens.hash(token))
                .map(invitation -> toPreview(invitation, now))
                .orElse(new JoinPreviewView(JoinLinkStatus.UNKNOWN, null, null, null));
    }

    /** Fails with the reason in plain words unless the link can be used now. Unknown link: 404. */
    @Transactional(readOnly = true)
    public void requireOpen(String token) {
        FamilyInvitation invitation = familyInvitationRepository
                .findByTokenHash(invitationTokens.hash(token))
                .orElseThrow(() -> new ResourceNotFoundException("This link is not valid."));
        invitation.requireOpenAt(clock.instant());
    }

    private JoinPreviewView toPreview(FamilyInvitation invitation, Instant now) {
        return switch (invitation.stateAt(now)) {
            case PENDING ->
                new JoinPreviewView(
                        JoinLinkStatus.VALID,
                        familyGroupRepository
                                .findById(invitation.getFamilyGroupId())
                                .map(family -> family.getName())
                                .orElse(null),
                        invitation.getRole(),
                        ConsentTexts.NO_ALLERGY_DECLARATION_VERSION);
            case EXPIRED -> new JoinPreviewView(JoinLinkStatus.EXPIRED, null, null, null);
            case ACCEPTED -> new JoinPreviewView(JoinLinkStatus.USED, null, null, null);
            case REVOKED -> new JoinPreviewView(JoinLinkStatus.REVOKED, null, null, null);
        };
    }
}
