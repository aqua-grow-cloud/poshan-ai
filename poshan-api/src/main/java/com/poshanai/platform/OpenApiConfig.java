package com.poshanai.platform;

import io.swagger.v3.oas.models.media.Schema;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Shapes the published API description so the web app's generated types are exact.
 *
 * <p>Everything the API sends is always present unless the field is marked {@code @Schema(nullable = true)},
 * so a response property is listed as required unless it is nullable. (Request properties are made required by
 * their validation annotations, so they are left alone.)
 */
@Configuration
class OpenApiConfig {

    private static final String REQUEST_SUFFIX = "Request";

    @Bean
    OpenApiCustomizer responsePropertiesAreRequired() {
        return openApi -> openApi.getComponents().getSchemas().forEach((name, schema) -> {
            if (!name.endsWith(REQUEST_SUFFIX) && schema.getProperties() != null) {
                schema.setRequired(requiredPropertiesOf(schema));
            }
        });
    }

    @SuppressWarnings("rawtypes")
    private static List<String> requiredPropertiesOf(Schema<?> schema) {
        return schema.getProperties().entrySet().stream()
                .filter(property -> !isNullable((Schema) property.getValue()))
                .map(property -> (String) property.getKey())
                .toList();
    }

    @SuppressWarnings("rawtypes")
    private static boolean isNullable(Schema property) {
        return Boolean.TRUE.equals(property.getNullable())
                || (property.getTypes() != null && property.getTypes().contains("null"));
    }
}
