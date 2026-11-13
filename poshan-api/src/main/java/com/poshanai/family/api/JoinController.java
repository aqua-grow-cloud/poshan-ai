package com.poshanai.family.api;

import com.poshanai.family.JoinCommand;
import com.poshanai.family.JoinLinkService;
import com.poshanai.family.JoinPreviewView;
import com.poshanai.family.JoinService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The public side of join links: no session, no sign-in. The link secret is the only credential, so it goes in
 * the request body (never in a URL that gets logged), and nothing here echoes it back.
 */
@RestController
@RequestMapping("/api/v1/join")
@RequiredArgsConstructor
class JoinController {

    record PreviewRequest(@NotBlank @Size(max = 200) String token) {

        @Override
        public String toString() {
            return "PreviewRequest[hidden]";
        }
    }

    record JoinRequest(
            @NotBlank @Size(max = 200) String token,
            @NotBlank @Size(max = 80) String firstName,
            @NotBlank @Size(max = 80) String lastName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 128) String password,
            @NotBlank String declarationVersion) {

        @Override
        public String toString() {
            return "JoinRequest[hidden]";
        }
    }

    private final JoinLinkService joinLinkService;
    private final JoinService joinService;

    @PostMapping("/preview")
    JoinPreviewView preview(@Valid @RequestBody PreviewRequest request) {
        return joinLinkService.preview(request.token());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void join(@Valid @RequestBody JoinRequest request) {
        joinService.join(new JoinCommand(
                request.token(),
                request.firstName(),
                request.lastName(),
                request.email(),
                request.password(),
                request.declarationVersion()));
    }
}
