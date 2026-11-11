package com.poshanai.identity.api;

import com.poshanai.identity.CurrentUser;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
class MeController {

    record MeResponse(String subject, String email, String displayName, List<String> roles) {}

    @GetMapping
    MeResponse me(Authentication authentication) {
        CurrentUser user = CurrentUser.from(authentication);
        return new MeResponse(user.subject(), user.email(), user.displayName(), user.roles());
    }
}
