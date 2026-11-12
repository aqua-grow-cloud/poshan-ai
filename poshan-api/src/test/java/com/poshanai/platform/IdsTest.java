package com.poshanai.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdsTest {

    @Test
    void generatesVersion7Variant2Uuids() {
        UUID id = Ids.newId();

        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2);
    }

    @Test
    void idsCreatedLaterSortLater() throws InterruptedException {
        UUID first = Ids.newId();
        Thread.sleep(3);
        UUID second = Ids.newId();

        assertThat(first.toString()).isLessThan(second.toString());
    }

    @Test
    void idsAreUnique() {
        assertThat(java.util.stream.Stream.generate(Ids::newId).limit(10_000).distinct())
                .hasSize(10_000);
    }
}
