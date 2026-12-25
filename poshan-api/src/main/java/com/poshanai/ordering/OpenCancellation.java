package com.poshanai.ordering;

import java.time.Instant;
import java.util.UUID;

public record OpenCancellation(UUID id, String name, String email, String contractNo, Instant receivedAt) {}
