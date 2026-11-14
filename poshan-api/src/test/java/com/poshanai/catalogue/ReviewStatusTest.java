package com.poshanai.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReviewStatusTest {

    @Test
    void forwardOneStepAtATime() {
        assertThat(ReviewStatus.DRAFT.canMoveTo(ReviewStatus.REVIEWED)).isTrue();
        assertThat(ReviewStatus.REVIEWED.canMoveTo(ReviewStatus.PUBLISHED)).isTrue();
        assertThat(ReviewStatus.DRAFT.canMoveTo(ReviewStatus.PUBLISHED)).isFalse();
    }

    @Test
    void backToDraftFromEitherLaterState() {
        assertThat(ReviewStatus.REVIEWED.canMoveTo(ReviewStatus.DRAFT)).isTrue();
        assertThat(ReviewStatus.PUBLISHED.canMoveTo(ReviewStatus.DRAFT)).isTrue();
        assertThat(ReviewStatus.PUBLISHED.canMoveTo(ReviewStatus.REVIEWED)).isFalse();
    }

    @Test
    void stayingWhereYouAreIsNotAMove() {
        for (ReviewStatus status : ReviewStatus.values()) {
            assertThat(status.canMoveTo(status)).isFalse();
        }
    }
}
