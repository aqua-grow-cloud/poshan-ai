package com.poshanai.platform;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * After the local session is cleared, tells the web app where to send the browser to end the Keycloak
 * session too. A JSON body is returned instead of a redirect because the web app calls logout with
 * {@code fetch}, which cannot follow a cross-origin redirect into a page navigation.
 */
class KeycloakLogoutSuccessHandler implements LogoutSuccessHandler {

    private final PoshanProperties poshanProperties;

    KeycloakLogoutSuccessHandler(PoshanProperties poshanProperties) {
        this.poshanProperties = poshanProperties;
    }

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        UriComponentsBuilder logoutUrl = UriComponentsBuilder.fromUriString(
                        poshanProperties.keycloak().endSessionUrl())
                .queryParam("post_logout_redirect_uri", poshanProperties.appBaseUrl() + "/");
        if (authentication != null && authentication.getPrincipal() instanceof OidcUser user) {
            logoutUrl.queryParam("id_token_hint", user.getIdToken().getTokenValue());
        } else {
            logoutUrl.queryParam("client_id", "poshan-web");
        }
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // The URL is built from configuration and a token; encode() guarantees it contains no quotes.
        response.getWriter()
                .write("{\"logoutUrl\":\"" + logoutUrl.encode().build().toUriString() + "\"}");
    }
}
