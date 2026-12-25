package com.poshanai.platform;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Timed work belongs to the commercial service only; the family pilot starts no scheduler. */
@Configuration
@EnableScheduling
@ConditionalOnCommercial
class SchedulingConfig {}
