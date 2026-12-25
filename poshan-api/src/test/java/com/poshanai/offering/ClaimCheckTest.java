package com.poshanai.offering;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.offering.internal.ClaimCheck;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ClaimCheckTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "A detox drink",
                "Entgiftet den Körper",
                "Heilt Husten",
                "Cures a cold",
                "Lowers cholesterol",
                "Ein Fettverbrenner"
            })
    void findsClaims(String text) {
        assertThat(ClaimCheck.claimsIn(text)).isNotEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"High in protein", "Health food", "Secured lid", "Gesund und lecker", "A treat for lunch"})
    void leavesOrdinaryWordsAlone(String text) {
        assertThat(ClaimCheck.claimsIn(text)).isEmpty();
    }
}
