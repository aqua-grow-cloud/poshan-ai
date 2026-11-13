package com.poshanai.family;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.family.internal.InvitationTokens;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class InvitationTokensTest {

    private final InvitationTokens invitationTokens = new InvitationTokens();

    @Test
    void tokensCarry256BitsAndAreUrlSafe() {
        String token = invitationTokens.newToken();

        assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
    }

    @Test
    void tokensDoNotRepeat() {
        assertThat(Stream.generate(invitationTokens::newToken).limit(5_000).distinct())
                .hasSize(5_000);
    }

    @Test
    void theStoredHashIsStableAndNotTheToken() {
        String token = invitationTokens.newToken();

        assertThat(invitationTokens.hash(token))
                .isEqualTo(invitationTokens.hash(token))
                .hasSize(64)
                .isNotEqualTo(token);
        assertThat(invitationTokens.hash(token)).isNotEqualTo(invitationTokens.hash(invitationTokens.newToken()));
    }
}
