package com.poshanai.family;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.family.internal.FamilyGroup;
import com.poshanai.family.internal.FamilyGroupRepository;
import com.poshanai.family.internal.InvitationStatus;
import com.poshanai.family.internal.MembershipStatus;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The family groups themselves. Who may call this is decided by the services in front of it. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class FamilyService {

    private final FamilyGroupRepository familyGroupRepository;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional
    public FamilyView create(UUID actorUserId, String name, String description) {
        FamilyGroup family = familyGroupRepository.save(FamilyGroup.create(
                name.strip(), description == null ? "" : description.strip(), actorUserId, clock.instant()));
        auditService.record(
                AuditAction.FAMILY_CREATED, actorUserId, family.getId(), "family_group", family.getId(), Map.of());
        return toView(family);
    }

    @Transactional
    public void rename(UUID familyGroupId, String name, UUID actorUserId) {
        FamilyGroup family = familyGroupRepository
                .findById(familyGroupId)
                .orElseThrow(() -> new ResourceNotFoundException("This family does not exist."));
        family.rename(name.strip(), clock.instant());
        auditService.record(
                AuditAction.FAMILY_RENAMED, actorUserId, familyGroupId, "family_group", familyGroupId, Map.of());
    }

    @Transactional(readOnly = true)
    public List<FamilySummaryView> summaries() {
        return familyGroupRepository.summaries(MembershipStatus.ACTIVE, InvitationStatus.PENDING, clock.instant());
    }

    /** Unknown id: 404, the same answer as for a family the caller may not see. */
    @Transactional(readOnly = true)
    public FamilyView get(UUID familyGroupId) {
        return familyGroupRepository
                .findById(familyGroupId)
                .map(FamilyService::toView)
                .orElseThrow(() -> new ResourceNotFoundException("This family does not exist."));
    }

    private static FamilyView toView(FamilyGroup family) {
        return new FamilyView(family.getId(), family.getName(), family.getDescription());
    }
}
