package com.poshanai.identity.api;

import com.poshanai.identity.CurrentUser;
import com.poshanai.platform.AuthenticationRequiredException;
import java.util.List;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.ClaimAccessor;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * The web edge of identity, and the only place that knows the token's claim names. Controllers (in any
 * module) receive Spring's {@link Authentication} and turn it into the plain {@link CurrentUser} that
 * services use; services never see a security type.
 */
@Component
public class CurrentUserMapper {

    private static final String ROLE_PREFIX = "ROLE_";

    /** For controllers: the caller, or a 401 when the request carries no person (never expected after the filters). */
    public CurrentUser toCurrentUser(Authentication authentication) {
        return findCurrentUser(authentication)
                .orElseThrow(() -> new AuthenticationRequiredException("Authentication is required."));
    }

    /** Empty for authentications that carry no person: anything that is neither a browser OIDC login nor a bearer JWT. */
    Optional<CurrentUser> findCurrentUser(Authentication authentication) {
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
