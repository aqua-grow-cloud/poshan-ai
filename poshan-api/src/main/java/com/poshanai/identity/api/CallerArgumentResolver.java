package com.poshanai.identity.api;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.CurrentUser;
import com.poshanai.identity.UserAccountService;
import com.poshanai.platform.AuthenticationRequiredException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * The web edge of identity: turns the framework's {@link Authentication} into the plain types services
 * use (reading only; accounts are created at authentication, see {@link AccountProvisioningListener}), so a controller declares {@code CurrentUser caller} or {@code AccountView account} and no service
 * ever sees a security or HTTP type. The caller always comes from the validated security context.
 */
@Component
@RequiredArgsConstructor
class CallerArgumentResolver implements HandlerMethodArgumentResolver {

    private final CurrentUserMapper currentUserMapper;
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
        CurrentUser caller = currentUserMapper
                .from(authentication)
                .orElseThrow(() -> new AuthenticationRequiredException("Authentication is required."));
        return parameter.getParameterType() == CurrentUser.class ? caller : userAccountService.find(caller);
    }
}
