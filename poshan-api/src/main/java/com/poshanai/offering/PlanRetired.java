package com.poshanai.offering;

import java.time.LocalDate;
import java.util.UUID;

public record PlanRetired(UUID eventId, UUID planId, String planName, LocalDate from) {}
