package com.poshanai.ai;

import java.util.List;
import java.util.UUID;

/** A recipe the AI may choose. Nothing about any person. */
public record PlanCandidate(UUID id, String name, String cuisine, int totalMinutes, List<String> dietTags) {}
