package com.poshanai.offering;

import java.time.LocalDate;
import java.util.UUID;

public record PlanPublished(UUID eventId, UUID planId, UUID planVersionId, String planName, LocalDate firstWeek) {}
