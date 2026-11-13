package com.poshanai.family;

import java.util.List;

public record FamilyDetailView(FamilyView family, List<MemberView> members, List<InvitationView> invitations) {}
