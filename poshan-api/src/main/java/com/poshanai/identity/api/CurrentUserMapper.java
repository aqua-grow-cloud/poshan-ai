package com.poshanai.identity.api;

import com.poshanai.identity.CurrentUser;
import java.util.List;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.ClaimAccessor;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * The only place that knows the token's claim names. Turns the framework's {@link Authentication} into the
 * plain {@link CurrentUser} the services use. Returns empty for authentications that carry no person
 * (anything that is neither a browser OIDC login nor a bearer JWT).
 */
@Component
class CurrentUserMapper {

    private static final String ROLE_PREFIX = "ROLE_";

    Optional<CurrentUser> from(Authentication authentication) {
        if (authentication == null) {
            return Optional.empty();
        }
        ClaimAccessor claims = switch (authentication.getPrincipal()) {
            case OidcUser oidcUser -> oidcUser;
            case Jwt jwt -> jwt;
            default -> null;
        };
        if (claims == null) {
            return Optional.empty();
        }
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
        return Optional.of(
                new CurrentUser(claims.getClaimAsString("sub"), claims.getClaimAsString("email"), name, roles));
    }
}
