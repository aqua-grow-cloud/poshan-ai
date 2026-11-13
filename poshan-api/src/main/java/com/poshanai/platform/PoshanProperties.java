package com.poshanai.platform;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Application settings under the {@code poshan} prefix. */
@Validated
@ConfigurationProperties(prefix = "poshan")
public record PoshanProperties(
        @NotBlank String appBaseUrl,
        @NotNull @Valid Keycloak keycloak,
        @NotNull @Valid Build build) {

    /** The release this process was built from; {@code dev} outside the release pipeline. */
    public record Build(@NotBlank String version, @NotBlank String commit) {}

    public record Keycloak(
            @NotBlank String realm,
            @NotBlank String publicUrl,
            @NotBlank String internalUrl,
            @NotBlank String adminClientId,
            @NotBlank String adminClientSecret) {

        /** Browser-facing end-session endpoint of the realm. */
        public String endSessionUrl() {
            return publicUrl + "/realms/" + realm + "/protocol/openid-connect/logout";
        }
    }
}
