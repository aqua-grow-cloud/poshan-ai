package com.poshanai.identity;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.ClaimAccessor;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * The authenticated caller, taken only from the validated security context. Never built from request
 * parameters or bodies.
 */
public record CurrentUser(String subject, String email, String displayName, List<String> roles) {

    private static final String ROLE_PREFIX = "ROLE_";

    public static CurrentUser from(Authentication authentication) {
        ClaimAccessor claims = switch (authentication.getPrincipal()) {
            case OidcUser oidcUser -> oidcUser;
            case Jwt jwt -> jwt;
            default -> throw new IllegalStateException("Unsupported principal type");
        };
        String name = claims.getClaimAsString("name");
        if (name == null || name.isBlank()) {
            name = claims.getClaimAsString("preferred_username");
        }
        List<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(ROLE_PREFIX))
                .map(authority -> authority.substring(ROLE_PREFIX.length()))
                .sorted()
                .toList();
        return new CurrentUser(claims.getClaimAsString("sub"), claims.getClaimAsString("email"), name, roles);
    }
}
