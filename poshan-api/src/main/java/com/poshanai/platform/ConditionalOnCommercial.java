package com.poshanai.platform;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * Exists only where the commercial service is switched on (ADR 0014). Put it on every controller and scheduled job
 * of that service: in the family pilot its addresses then answer 404 and its jobs never run.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(prefix = "poshan.commercial", name = "enabled", havingValue = "true")
public @interface ConditionalOnCommercial {}
