package com.poshanai.identity.api;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.ConsentTexts;
import com.poshanai.identity.Consents;
import com.poshanai.identity.CurrentUser;
import com.poshanai.identity.UserAccounts;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;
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
class MeController {

    record MeResponse(
            UUID userId,
            String subject,
            String email,
            String displayName,
            List<String> roles,
            boolean operator,
            boolean consentRequired,
            String declarationVersion) {}

    record DeclarationRequest(@NotBlank String textVersion) {}

    private final UserAccounts accounts;
    private final Consents consents;

    MeController(UserAccounts accounts, Consents consents) {
        this.accounts = accounts;
        this.consents = consents;
    }

    @GetMapping
    MeResponse me(Authentication authentication) {
        AccountView account = accounts.resolve(authentication);
        CurrentUser user = CurrentUser.from(authentication);
        return new MeResponse(
                account.id(),
                account.subject(),
                account.email(),
                account.displayName(),
                user.roles(),
                account.operator(),
                !consents.hasNoAllergyDeclaration(account.id()),
                ConsentTexts.NO_ALLERGY_DECLARATION_VERSION);
    }

    @PostMapping("/consents/no-allergy-declaration")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void declareNoAllergies(Authentication authentication, @Valid @RequestBody DeclarationRequest request) {
        consents.grantNoAllergyDeclaration(accounts.resolve(authentication).id(), request.textVersion());
    }
}
