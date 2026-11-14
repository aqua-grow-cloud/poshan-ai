-- Milestone 4, part 3: a record of each AI planning request, for the daily limit and for understanding failures. It
-- holds no prompt, no preferences, no recipe names and no answer: only who asked, for which week, which provider
-- and model, how it ended and how long it took. Additive: the previous release ignores it.
CREATE TABLE mealplanning.generation_run (
    id               UUID        PRIMARY KEY,
    owner_user_id    UUID        NOT NULL REFERENCES identity.user_account (id),
    family_group_id  UUID        NOT NULL REFERENCES family.family_group (id),
    week_start       DATE        NOT NULL,
    provider         TEXT        NOT NULL,
    model            TEXT        NOT NULL,
    outcome          TEXT        NOT NULL CHECK (outcome IN ('SUCCESS', 'REJECTED', 'PROVIDER_ERROR')),
    -- A fixed code such as UNKNOWN_RECIPE or MISSING_SLOT, never text from the model.
    rejection_reason TEXT,
    duration_ms      INTEGER     NOT NULL CHECK (duration_ms >= 0),
    created_at       TIMESTAMPTZ NOT NULL
);
CREATE INDEX generation_run_owner_time ON mealplanning.generation_run (owner_user_id, created_at);
