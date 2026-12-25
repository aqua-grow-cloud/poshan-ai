package com.poshanai.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.poshanai.support.IntegrationTest;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.modulith.events.core.EventPublicationRegistry;
import org.springframework.modulith.events.core.Staleness;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/** An event is saved with the change that caused it and reaches its listener even after a failure or a crash. */
@TestPropertySource(properties = "poshan.commercial.enabled=true")
@Import(SavedEventsIT.Listener.class)
class SavedEventsIT extends IntegrationTest {

    record SomethingHappened(UUID id) {}

    @TestConfiguration
    static class Listener {

        private final List<UUID> delivered = new CopyOnWriteArrayList<>();
        private volatile boolean broken;

        // Methods, not fields: Spring wraps this bean in a proxy, whose own fields are empty.
        List<UUID> delivered() {
            return delivered;
        }

        void setBroken(boolean broken) {
            this.broken = broken;
        }

        @ApplicationModuleListener
        void on(SomethingHappened event) {
            if (broken) {
                throw new IllegalStateException("listener is broken");
            }
            delivered.add(event.id());
        }
    }

    @Autowired
    private Listener listener;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EventRetryJob eventRetryJob;

    @Autowired
    private EventPublicationRegistry eventPublicationRegistry;

    @Autowired
    private Staleness staleness;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final UUID id = UUID.randomUUID();

    @BeforeEach
    void startClean() {
        jdbcTemplate.update("DELETE FROM platform.event_publication");
        listener.setBroken(false);
        listener.delivered().clear();
    }

    @Test
    void aDeliveredEventIsNotKept() {
        publish();

        await().untilAsserted(() -> assertThat(saved()).isZero());
        assertThat(listener.delivered()).containsExactly(id);
    }

    @Test
    void anEventOfARolledBackChangeNeverHappened() {
        transactionTemplate.executeWithoutResult(status -> {
            applicationEventPublisher.publishEvent(new SomethingHappened(id));
            assertThat(saved()).isEqualTo(1);
            status.setRollbackOnly();
        });

        assertThat(saved()).isZero();
        assertThat(listener.delivered()).isEmpty();
    }

    @Test
    void anEventWhoseListenerFailedIsDeliveredLater() {
        listener.setBroken(true);
        publish();
        await().untilAsserted(() -> assertThat(status()).isEqualTo("FAILED"));

        listener.setBroken(false);
        makeOlder(Duration.ofHours(1));
        eventRetryJob.retryFailed();

        await().untilAsserted(() -> assertThat(saved()).isZero());
        assertThat(listener.delivered()).containsExactly(id);
    }

    @Test
    void anEventCutOffByACrashIsDeliveredLater() {
        listener.setBroken(true);
        publish();
        await().untilAsserted(() -> assertThat(status()).isEqualTo("FAILED"));
        // What a crash leaves: the row still says that a listener is working on it.
        jdbcTemplate.update("UPDATE platform.event_publication SET status = 'PROCESSING'");
        listener.setBroken(false);

        eventPublicationRegistry.markStalePublicationsFailed(staleness);
        assertThat(status()).as("still within the time a listener may take").isEqualTo("PROCESSING");
        makeOlder(Duration.ofHours(1));
        eventPublicationRegistry.markStalePublicationsFailed(staleness);
        assertThat(status()).isEqualTo("FAILED");
        eventRetryJob.retryFailed();

        await().untilAsserted(() -> assertThat(saved()).isZero());
        assertThat(listener.delivered()).containsExactly(id);
    }

    private void publish() {
        transactionTemplate.executeWithoutResult(
                status -> applicationEventPublisher.publishEvent(new SomethingHappened(id)));
    }

    private void makeOlder(Duration age) {
        jdbcTemplate.update(
                "UPDATE platform.event_publication SET publication_date = publication_date - make_interval(secs => ?)",
                age.toSeconds());
    }

    private int saved() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM platform.event_publication", Integer.class);
    }

    private String status() {
        return jdbcTemplate.queryForObject("SELECT status FROM platform.event_publication", String.class);
    }
}
