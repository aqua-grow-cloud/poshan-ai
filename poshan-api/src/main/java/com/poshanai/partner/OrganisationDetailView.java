package com.poshanai.partner;

import java.util.List;

public record OrganisationDetailView(OrganisationView organisation, List<OrganisationMemberView> members) {}
