-- Commercial service, stage 0 (ADR 0014): events that survive a crash, and jobs that run once.
-- Additive: the previous release ignores these tables.
CREATE SCHEMA platform;

-- Spring Modulith's event publication registry. The columns are the library's (2.1.1, structure v2) and it reads
-- and writes this table itself. Events carry ids only, never personal or nutrition data.
CREATE TABLE platform.event_publication (
    id                     UUID        PRIMARY KEY,
    listener_id            TEXT        NOT NULL,
    event_type             TEXT        NOT NULL,
    serialized_event       TEXT        NOT NULL,
    publication_date       TIMESTAMPTZ NOT NULL,
    completion_date        TIMESTAMPTZ,
    status                 TEXT,
    completion_attempts    INT,
    last_resubmission_date TIMESTAMPTZ
);
CREATE INDEX event_publication_serialized_event ON platform.event_publication USING hash (serialized_event);
CREATE INDEX event_publication_completion_date ON platform.event_publication (completion_date);

-- One row per finished piece of scheduled work, for example job 'weekly-lock' with key '2027-W05'.
CREATE TABLE platform.job_run (
    id       UUID        PRIMARY KEY,
    job_name TEXT        NOT NULL,
    run_key  TEXT        NOT NULL,
    ran_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT job_run_name_key UNIQUE (job_name, run_key)
);
