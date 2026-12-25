package com.poshanai.identity.api;

import com.poshanai.identity.ConsentTexts;
import com.poshanai.identity.EmailVerificationService;
import com.poshanai.identity.RegisterCommand;
import com.poshanai.identity.RegistrationService;
import com.poshanai.platform.ConditionalOnCommercial;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Public sign-up and email confirmation. Secrets travel in request bodies only, never in a URL that gets logged. */
@RestController
@RequestMapping("/api/v1")
@ConditionalOnCommercial
@RequiredArgsConstructor
class RegistrationController {

    record TermsResponse(String customerTermsVersion, String partnerTermsVersion) {}

    record RegisterRequest(
            @NotBlank @Size(max = 80) String firstName,
            @NotBlank @Size(max = 80) String lastName,
            @NotBlank @Email @Size(max = 254) String email,
            // Checked here as well as by the sign-in system, so a taken email cannot be told by which error comes back.
            @NotBlank @Size(min = 8, max = 128) String password,
            boolean adult,
            @NotBlank String termsVersion,
            boolean marketing) {

        @Override
        public String toString() {
            return "RegisterRequest[hidden]";
        }
    }

    record VerifyRequest(@NotBlank @Size(max = 200) String token) {

        @Override
        public String toString() {
            return "VerifyRequest[hidden]";
        }
    }

    private final RegistrationService registrationService;
    private final EmailVerificationService emailVerificationService;
    private final CallerAccounts callerAccounts;

    @GetMapping("/registration/terms")
    TermsResponse terms() {
        return new TermsResponse(ConsentTexts.CUSTOMER_TERMS_VERSION, ConsentTexts.PARTNER_TERMS_VERSION);
    }

    /** Always 202 for a complete form, whether or not the email already has an account. */
    @PostMapping("/registration")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void register(@Valid @RequestBody RegisterRequest request) {
        registrationService.register(new RegisterCommand(
                request.firstName(),
                request.lastName(),
                request.email(),
                request.password(),
                request.adult(),
                request.termsVersion(),
                request.marketing()));
    }

    @PostMapping("/registration/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void verifyEmail(@Valid @RequestBody VerifyRequest request) {
        emailVerificationService.verify(request.token());
    }

    @PostMapping("/me/email-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void sendVerificationAgain(Authentication authentication) {
        emailVerificationService.requestAgain(callerAccounts.of(authentication).id());
    }
}
