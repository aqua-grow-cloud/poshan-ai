package com.poshanai.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.poshanai.support.IntegrationTest;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class JobRunnerIT extends IntegrationTest {

    private static final String JOB = "test-job";

    @Autowired
    private JobRunner jobRunner;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final AtomicInteger runs = new AtomicInteger();

    @BeforeEach
    void forgetEarlierRuns() {
        jdbcTemplate.update("DELETE FROM platform.job_run");
    }

    @Test
    void runningAJobTwiceHasNoExtraEffect() {
        assertThat(jobRunner.runOnce(JOB, "2027-W05", runs::incrementAndGet)).isTrue();
        assertThat(jobRunner.runOnce(JOB, "2027-W05", runs::incrementAndGet)).isFalse();

        assertThat(runs).hasValue(1);
    }

    @Test
    void anotherKeyOrAnotherJobRunsOnItsOwn() {
        jobRunner.runOnce(JOB, "2027-W05", runs::incrementAndGet);
        jobRunner.runOnce(JOB, "2027-W06", runs::incrementAndGet);
        jobRunner.runOnce("other-job", "2027-W05", runs::incrementAndGet);

        assertThat(runs).hasValue(3);
    }

    @Test
    void workThatFailsHalfwayLeavesNothingBehindAndRunsAgain() {
        assertThatThrownBy(() -> jobRunner.runOnce(JOB, "2027-W05", () -> {
                    writeRow("half-done");
                    throw new IllegalStateException("cut off");
                }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(rows()).isZero();

        assertThat(jobRunner.runOnce(JOB, "2027-W05", () -> writeRow("done"))).isTrue();
        assertThat(rows()).isEqualTo(2);
    }

    @Test
    void twoInstancesAtTheSameMomentRunItOnce() throws Exception {
        CountDownLatch firstIsWorking = new CountDownLatch(1);
        CountDownLatch letFirstFinish = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = pool.submit(() -> jobRunner.runOnce(JOB, "2027-W05", () -> {
                runs.incrementAndGet();
                firstIsWorking.countDown();
                await(letFirstFinish);
            }));
            assertThat(firstIsWorking.await(10, TimeUnit.SECONDS)).isTrue();
            Callable<Boolean> sameJob = () -> jobRunner.runOnce(JOB, "2027-W05", runs::incrementAndGet);
            Future<Boolean> second = pool.submit(sameJob);
            // The second is held back by the first one's uncommitted record.
            Thread.sleep(300);
            assertThat(second.isDone()).isFalse();
            letFirstFinish.countDown();

            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactly(true, false);
        }
        assertThat(runs).hasValue(1);
    }

    /** Stands for the work's own database change; the table's columns happen to suit. */
    private void writeRow(String key) {
        jdbcTemplate.update(
                "INSERT INTO platform.job_run (id, job_name, run_key, ran_at) VALUES (?, 'work', ?, now())",
                Ids.newId(),
                key);
    }

    private int rows() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM platform.job_run", Integer.class);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
