package com.poshanai.identity.api;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.ConsentService;
import com.poshanai.identity.ConsentTexts;
import com.poshanai.identity.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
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
            String subject,
            String email,
            String displayName,
            List<String> roles,
            boolean operator,
            boolean consentRequired,
            String declarationVersion) {}

    record DeclarationRequest(@NotBlank String textVersion) {}

    private final ConsentService consentService;

    @GetMapping
    MeResponse me(AccountView account, CurrentUser caller) {
        return new MeResponse(
                account.id(),
                account.subject(),
                account.email(),
                account.displayName(),
                caller.roles(),
                account.operator(),
                !consentService.hasNoAllergyDeclaration(account.id()),
                ConsentTexts.NO_ALLERGY_DECLARATION_VERSION);
    }

    @PostMapping("/consents/no-allergy-declaration")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void declareNoAllergies(AccountView account, @Valid @RequestBody DeclarationRequest request) {
        consentService.grantNoAllergyDeclaration(account.id(), request.textVersion());
    }
}
