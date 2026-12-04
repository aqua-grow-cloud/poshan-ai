package com.poshanai.identity.internal;

import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.ExternalServiceException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.PoshanProperties;
import com.poshanai.platform.ResourceNotFoundException;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Talks to the Keycloak Admin API as the {@code poshan-admin} service account. The only class that knows
 * Keycloak's endpoints and error shapes (checked against Keycloak 26.8.2). Nothing here logs passwords,
 * request bodies or tokens.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KeycloakAdminClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final Duration TOKEN_MARGIN = Duration.ofSeconds(30);

    private final PoshanProperties poshanProperties;
    private final Clock clock;

    private final RestClient restClient = restClient();

    private volatile CachedToken cachedToken;

    /** Creates a login and returns its id, which equals the {@code sub} claim of that person's tokens. */
    public String createUser(String email, String firstName, String lastName, String password) {
        Map<String, Object> body = Map.of(
                "username", email,
                "email", email,
                "firstName", firstName,
                "lastName", lastName,
                "enabled", true,
                "credentials", List.of(Map.of("type", "password", "value", password, "temporary", false)));
        try {
            URI location = restClient
                    .post()
                    .uri(usersUrl())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity()
                    .getHeaders()
                    .getLocation();
            if (location == null) {
                throw new ExternalServiceException("The sign-in system did not confirm the new account.");
            }
            String path = location.getPath();
            return path.substring(path.lastIndexOf('/') + 1);
        } catch (HttpClientErrorException.Conflict conflict) {
            throw new BusinessRuleViolationException("An account with this email already exists. Sign in instead.");
        } catch (HttpClientErrorException.BadRequest rejected) {
            throw new InvalidInputException(rejectionReason(rejected));
        } catch (HttpClientErrorException unauthorized) {
            cachedToken = null;
            log.warn(
                    "The sign-in system refused the account service ({})",
                    unauthorized.getStatusCode().value());
            throw new ExternalServiceException("The sign-in system is not available. Try again later.");
        } catch (RestClientException unavailable) {
            log.warn(
                    "The sign-in system could not be reached: {}",
                    unavailable.getClass().getSimpleName());
            throw new ExternalServiceException("The sign-in system is not available. Try again later.");
        }
    }

    /**
     * Changes first and last name of an existing login and nothing else. The user is read first and written
     * back whole: Keycloak's user profile validates the full representation, so a partial update would be
     * refused for the missing email.
     */
    @SuppressWarnings("unchecked")
    public void updateName(String userId, String firstName, String lastName) {
        try {
            Map<String, Object> user = new java.util.HashMap<>(restClient
                    .get()
                    .uri(usersUrl() + "/" + userId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken())
                    .retrieve()
                    .body(Map.class));
            user.put("firstName", firstName);
            user.put("lastName", lastName);
            restClient
                    .put()
                    .uri(usersUrl() + "/" + userId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(user)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound missing) {
            throw new ResourceNotFoundException("Your sign-in account was not found.");
        } catch (HttpClientErrorException.BadRequest rejected) {
            throw new InvalidInputException(rejectionReason(rejected));
        } catch (HttpClientErrorException unauthorized) {
            cachedToken = null;
            log.warn(
                    "The sign-in system refused the account service ({})",
                    unauthorized.getStatusCode().value());
            throw new ExternalServiceException("The sign-in system is not available. Try again later.");
        } catch (RestClientException unavailable) {
            log.warn(
                    "The sign-in system could not be reached: {}",
                    unavailable.getClass().getSimpleName());
            throw new ExternalServiceException("The sign-in system is not available. Try again later.");
        }
    }

    public void deleteUser(String userId) {
        try {
            restClient
                    .delete()
                    .uri(usersUrl() + "/" + userId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken())
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException failure) {
            log.error(
                    "Could not delete login {} in the sign-in system: {}",
                    userId,
                    failure.getClass().getSimpleName());
            throw new ExternalServiceException("The sign-in system is not available. Try again later.");
        }
    }

    private String adminToken() {
        CachedToken token = cachedToken;
        if (token != null && token.expiresAt().isAfter(clock.instant().plus(TOKEN_MARGIN))) {
            return token.value();
        }
        synchronized (this) {
            token = cachedToken;
            if (token != null && token.expiresAt().isAfter(clock.instant().plus(TOKEN_MARGIN))) {
                return token.value();
            }
            cachedToken = fetchToken();
            return cachedToken.value();
        }
    }

    @SuppressWarnings("unchecked")
    private CachedToken fetchToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", poshanProperties.keycloak().adminClientId());
        form.add("client_secret", poshanProperties.keycloak().adminClientSecret());
        try {
            Map<String, Object> response = restClient
                    .post()
                    .uri(poshanProperties.keycloak().internalUrl() + "/realms/"
                            + poshanProperties.keycloak().realm() + "/protocol/openid-connect/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
            String value = (String) response.get("access_token");
            long seconds = ((Number) response.getOrDefault("expires_in", 60)).longValue();
            return new CachedToken(value, clock.instant().plusSeconds(seconds));
        } catch (RestClientException | NullPointerException | ClassCastException failure) {
            log.warn(
                    "Could not get an access token for the account service: {}",
                    failure.getClass().getSimpleName());
            throw new ExternalServiceException("The sign-in system is not available. Try again later.");
        }
    }

    /** Keycloak says why it refused (for example the password rule); that text holds nothing secret. */
    private static String rejectionReason(HttpClientErrorException rejected) {
        try {
            Map<?, ?> body = rejected.getResponseBodyAs(Map.class);
            if (body != null && body.get("error_description") instanceof String reason) {
                return reason;
            }
            if (body != null && body.get("errorMessage") instanceof String reason) {
                return reason;
            }
        } catch (RuntimeException ignored) {
            // fall through to the generic text
        }
        return "The details were not accepted.";
    }

    private String usersUrl() {
        return poshanProperties.keycloak().internalUrl() + "/admin/realms/"
                + poshanProperties.keycloak().realm() + "/users";
    }

    private static RestClient restClient() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
        factory.setReadTimeout(TIMEOUT);
        return RestClient.builder().requestFactory(factory).build();
    }

    private record CachedToken(String value, Instant expiresAt) {}
}
