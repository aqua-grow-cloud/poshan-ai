package com.poshanai.family.api;

import com.poshanai.family.FamilyRole;
import com.poshanai.family.InvitationView;
import com.poshanai.family.MemberView;
import com.poshanai.family.MyFamilyService;
import com.poshanai.family.MyFamilyView;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.identity.api.CurrentUserMapper;
import com.poshanai.platform.PoshanProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The caller's own family. The URL never carries a family id: it comes from the caller's membership. */
@RestController
@RequestMapping("/api/v1/family")
@RequiredArgsConstructor
class MyFamilyController {

    record InvitationRequest(@Size(max = 80) String label) {}

    record RoleRequest(@NotNull FamilyRole role) {}

    record RenameRequest(@NotBlank @Size(max = 100) String name) {}

    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;
    private final MyFamilyService myFamilyService;
    private final PoshanProperties poshanProperties;

    @GetMapping
    MyFamilyView myFamily(Authentication authentication) {
        return myFamilyService.myFamily(caller(authentication));
    }

    @PatchMapping
    MyFamilyView rename(Authentication authentication, @Valid @RequestBody RenameRequest request) {
        return myFamilyService.rename(caller(authentication), request.name());
    }

    @PutMapping("/members/{userId}/role")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeMemberRole(
            Authentication authentication, @PathVariable UUID userId, @Valid @RequestBody RoleRequest request) {
        myFamilyService.changeMemberRole(caller(authentication), userId, request.role());
    }

    @GetMapping("/members")
    List<MemberView> members(Authentication authentication) {
        return myFamilyService.members(caller(authentication));
    }

    @DeleteMapping("/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMember(Authentication authentication, @PathVariable UUID userId) {
        myFamilyService.removeMember(caller(authentication), userId);
    }

    @PostMapping("/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    InvitationLinkResponse createInvitation(
            Authentication authentication, @Valid @RequestBody InvitationRequest request) {
        return InvitationLinkResponse.of(
                myFamilyService.createMemberInvitation(caller(authentication), request.label()), poshanProperties);
    }

    @GetMapping("/invitations")
    List<InvitationView> invitations(Authentication authentication) {
        return myFamilyService.invitations(caller(authentication));
    }

    @PostMapping("/invitations/{invitationId}/renew")
    InvitationLinkResponse renewInvitation(Authentication authentication, @PathVariable UUID invitationId) {
        return InvitationLinkResponse.of(
                myFamilyService.renewInvitation(caller(authentication), invitationId), poshanProperties);
    }

    @DeleteMapping("/invitations/{invitationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revokeInvitation(Authentication authentication, @PathVariable UUID invitationId) {
        myFamilyService.revokeInvitation(caller(authentication), invitationId);
    }

    private AccountView caller(Authentication authentication) {
        return userAccountService.find(currentUserMapper.toCurrentUser(authentication));
    }
}
