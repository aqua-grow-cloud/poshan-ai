package com.poshanai.identity.api;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.CurrentUser;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
class CallerWebConfig implements WebMvcConfigurer {

    static {
        // The caller is resolved from the security context; it is not a request parameter in the API contract.
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(CurrentUser.class, AccountView.class);
    }

    private final CallerArgumentResolver callerArgumentResolver;

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(callerArgumentResolver);
    }
}
