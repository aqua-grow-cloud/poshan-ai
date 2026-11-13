package com.poshanai.identity.api;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.CurrentUser;
import com.poshanai.identity.UserAccountService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.ClaimAccessor;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * The web edge of identity: turns the framework's {@link Authentication} into the plain types services
 * use, so a controller declares {@code CurrentUser caller} or {@code AccountView account} and no service
 * ever sees a security or HTTP type. The caller always comes from the validated security context.
 */
@Component
@RequiredArgsConstructor
class CallerArgumentResolver implements HandlerMethodArgumentResolver {

    private static final String ROLE_PREFIX = "ROLE_";

    private final UserAccountService userAccountService;

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        Class<?> type = parameter.getParameterType();
        return type == CurrentUser.class || type == AccountView.class;
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer container,
            NativeWebRequest request,
            WebDataBinderFactory binderFactory) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        CurrentUser caller = toCurrentUser(authentication);
        return parameter.getParameterType() == CurrentUser.class ? caller : userAccountService.resolve(caller);
    }

    private static CurrentUser toCurrentUser(Authentication authentication) {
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
        return new CurrentUser(
                claims.getClaimAsString("sub") /* the only place that knows the token claim name */,
                claims.getClaimAsString("email"),
                name,
                roles);
    }
}
