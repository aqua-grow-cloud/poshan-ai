package com.poshanai.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MealReasonTest {

    @Test
    void isReadableForPeople() {
        assertThat(MealReason.KITCHEN_FAILED.words()).isEqualTo("kitchen failed");
    }
}
