package com.poshanai.platform;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;

/**
 * Two filter chains.
 *
 * <ol>
 *   <li>Bearer chain: requests carrying {@code Authorization: Bearer} are validated as JWTs, statelessly.
 *       Used by integration tests and future non-browser clients.
 *   <li>Browser chain: everything else. The API is the OIDC client; tokens stay in the server-side session
 *       and the browser holds only a session cookie plus a CSRF token.
 * </ol>
 *
 * Unauthenticated requests always get 401 problem+json, never a redirect: the web app decides when to
 * start login by navigating to {@code /oauth2/authorization/keycloak}.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(PoshanProperties.class)
class SecurityConfig {

    /** Claim that carries realm roles in ID tokens and access tokens (see keycloak/realm). */
    static final String ROLES_CLAIM = "roles";

    /** Join links and sign-up are used by people who have no login yet; the link secret in the body is their credential. */
    private static final String[] NO_SESSION_PATHS = {
        "/api/v1/join", "/api/v1/join/**", "/api/v1/registration", "/api/v1/registration/**", "/api/v1/cancellations"
    };

    private static final String[] PUBLIC_PATHS = {
        "/actuator/health",
        "/actuator/health/**",
        "/api/v1/version",
        "/api/v1/join",
        "/api/v1/join/**",
        // Commercial service (ADR 0014); these answer 404 where it is switched off.
        "/api/v1/registration",
        "/api/v1/registration/**",
        "/api/v1/coverage",
        "/api/v1/markets",
        "/api/v1/markets/*/legal",
        "/api/v1/menu/**",
        "/api/v1/cancellations",
        "/api/v1/cancellations/*"
    };

    @Bean
    @Order(1)
    SecurityFilterChain bearerChain(HttpSecurity http) throws Exception {
        http.securityMatcher(SecurityConfig::hasBearerToken)
                .authorizeHttpRequests(auth -> auth.requestMatchers(PUBLIC_PATHS)
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // No cookies are used on this chain, so there is nothing for CSRF to protect.
                .csrf(csrf -> csrf.disable())
                .oauth2ResourceServer(
                        oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                                .authenticationEntryPoint(unauthorized())
                                .accessDeniedHandler(forbidden()));
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain browserChain(HttpSecurity http, LogoutSuccessHandler logoutSuccessHandler) throws Exception {
        http.authorizeHttpRequests(auth -> auth.requestMatchers(PUBLIC_PATHS)
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2Login(login -> login.defaultSuccessUrl("/", true))
                .logout(logout -> logout.logoutUrl("/logout").logoutSuccessHandler(logoutSuccessHandler))
                .csrf(csrf -> {
                    csrf.spa();
                    // No session or cookie is involved in joining, signing up or cancelling here, so there is nothing
                    // for CSRF to
                    // protect.
                    csrf.ignoringRequestMatchers(NO_SESSION_PATHS);
                })
                // Unauthenticated API calls get 401; there is no page to return to, so do not create a
                // session just to remember the request.
                .requestCache(cache -> cache.disable())
                .exceptionHandling(errors ->
                        errors.authenticationEntryPoint(unauthorized()).accessDeniedHandler(forbidden()));
        return http.build();
    }

    @Bean
    LogoutSuccessHandler logoutSuccessHandler(PoshanProperties properties) {
        return new KeycloakLogoutSuccessHandler(properties);
    }

    /** Browser logins: copy realm roles from the ID token into {@code ROLE_*} authorities. */
    @Bean
    GrantedAuthoritiesMapper oidcAuthoritiesMapper() {
        return authorities -> {
            Set<GrantedAuthority> mapped = new HashSet<>(authorities);
            for (GrantedAuthority authority : authorities) {
                if (authority instanceof OidcUserAuthority oidc) {
                    mapped.addAll(toRoleAuthorities(oidc.getIdToken().getClaimAsStringList(ROLES_CLAIM)));
                }
            }
            return mapped;
        };
    }

    private static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName(ROLES_CLAIM);
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    private static Collection<GrantedAuthority> toRoleAuthorities(List<String> roles) {
        if (roles == null) {
            return List.of();
        }
        return roles.stream()
                .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
    }

    private static boolean hasBearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        return header != null && header.regionMatches(true, 0, "Bearer ", 0, 7);
    }

    private static AuthenticationEntryPoint unauthorized() {
        return (request, response, exception) ->
                ProblemResponses.write(response, HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }

    private static AccessDeniedHandler forbidden() {
        return (request, response, exception) ->
                ProblemResponses.write(response, HttpStatus.FORBIDDEN, "You are not allowed to do this.");
    }
}
