package com.poshanai.platform;

import java.sql.Timestamp;
import java.time.Clock;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs a piece of scheduled work once per key, whatever happens around it: a restart, a second instance, a timer
 * that fires twice. The work and the record that it ran are one transaction, so work that fails or is cut off
 * leaves no record and runs again next time.
 *
 * <p>That holds for database changes only. Work that must reach another system publishes an event instead.
 */
@Component
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class JobRunner {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    /**
     * @param runKey what this run is for, for example the week {@code 2027-W05}; never the current time
     * @return whether the work ran now; false when it had already been done
     */
    @Transactional
    public boolean runOnce(String jobName, String runKey, Runnable work) {
        // Plain SQL because JPA has no atomic insert-if-absent. A second caller waits here until the first commits.
        int inserted = jdbcTemplate.update(
                "INSERT INTO platform.job_run (id, job_name, run_key, ran_at) VALUES (?, ?, ?, ?)"
                        + " ON CONFLICT (job_name, run_key) DO NOTHING",
                Ids.newId(),
                jobName,
                runKey,
                Timestamp.from(clock.instant()));
        if (inserted == 0) {
            return false;
        }
        work.run();
        return true;
    }
}
