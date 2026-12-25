package com.poshanai.identity.api;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** For controllers of any module: the account of whoever is calling, taken from the validated sign-in. */
@Component
@RequiredArgsConstructor
public class CallerAccounts {

    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;

    public AccountView of(Authentication authentication) {
        return userAccountService.find(currentUserMapper.toCurrentUser(authentication));
    }
}
