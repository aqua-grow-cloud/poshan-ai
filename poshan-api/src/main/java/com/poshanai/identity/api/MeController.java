package com.poshanai.identity.api;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.ConsentService;
import com.poshanai.identity.ConsentTexts;
import com.poshanai.identity.CurrentUser;
import com.poshanai.identity.UserAccountService;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
class MeController {

    record MeResponse(
            UUID userId,
            String loginId,
            @Schema(nullable = true) String email,
            @Schema(nullable = true) String displayName,
            List<String> roles,
            boolean operator,
            boolean consentRequired,
            String declarationVersion) {}

    record DeclarationRequest(@NotBlank String textVersion) {}

    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;
    private final ConsentService consentService;

    @GetMapping
    MeResponse me(Authentication authentication) {
        CurrentUser caller = currentUserMapper.toCurrentUser(authentication);
        AccountView account = userAccountService.find(caller);
        return new MeResponse(
                account.id(),
                account.loginId(),
                account.email(),
                account.displayName(),
                caller.roles(),
                account.operator(),
                !consentService.hasNoAllergyDeclaration(account.id()),
                ConsentTexts.NO_ALLERGY_DECLARATION_VERSION);
    }

    @PostMapping("/consents/no-allergy-declaration")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void declareNoAllergies(Authentication authentication, @Valid @RequestBody DeclarationRequest request) {
        AccountView account = userAccountService.find(currentUserMapper.toCurrentUser(authentication));
        consentService.grantNoAllergyDeclaration(account.id(), request.textVersion());
    }
}
