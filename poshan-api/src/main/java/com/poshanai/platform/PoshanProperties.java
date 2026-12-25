package com.poshanai.platform;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Application settings under the {@code poshan} prefix. */
@Validated
@ConfigurationProperties(prefix = "poshan")
public record PoshanProperties(
        @NotBlank String appBaseUrl,
        @NotNull @Valid Keycloak keycloak,
        @NotNull @Valid Build build,
        @NotNull @Valid Ai ai,
        @NotNull @Valid Commercial commercial) {

    /** The release this process was built from; {@code dev} outside the release pipeline. */
    public record Build(@NotBlank String version, @NotBlank String commit) {}

    /**
     * The commercial service (partner organisations, subscriptions, kitchens, delivery; ADR 0014). Off by default:
     * the family pilot runs the same code with this switched off.
     */
    public record Commercial(
            boolean enabled,
            @NotBlank String mailFrom,
            @NotNull AddressLookup addressLookup,
            @NotNull PaymentProvider paymentProvider,
            @NotBlank String seller,
            @NotNull Duration jobDelay) {

        /** Who takes the money: nobody (nothing can be ordered) or a stand-in that only pretends to. */
        public enum PaymentProvider {
            DISABLED,
            FAKE
        }

        /** Who checks delivery addresses: nobody (they stay unverified and cannot be ordered to) or a stand-in. */
        public enum AddressLookup {
            DISABLED,
            FAKE
        }
    }

    /**
     * AI planning. {@code provider} decides what plans the week: {@code disabled} (nothing, the default), {@code fake}
     * (a deterministic picker for tests and the dev stack) or {@code claude} or {@code ollama} (a model in the cluster, no key). The key is a secret from the environment.
     */
    public record Ai(
            @NotNull Provider provider,
            @NotBlank String model,
            String apiKey,
            @NotBlank String baseUrl,
            @NotBlank String apiVersion,
            @Positive int dailyLimit,
            @Positive int maxRepeats,
            @Positive int timeoutSeconds) {

        public enum Provider {
            DISABLED,
            FAKE,
            CLAUDE,
            OLLAMA
        }
    }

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
