-- Milestone 4, part 5: an AI request to propose changes to a recipe is recorded and counted like one that plans a
-- week, so the daily allowance covers both. The record still holds no content. Additive: the previous release
-- inserts plan runs without a kind, which the default covers, and always with a week, which the check requires.
ALTER TABLE mealplanning.generation_run
    ADD COLUMN kind TEXT NOT NULL DEFAULT 'PLAN' CHECK (kind IN ('PLAN', 'ADAPTATION')),
    ALTER COLUMN week_start DROP NOT NULL,
    ADD CONSTRAINT generation_run_plan_has_week CHECK (kind <> 'PLAN' OR week_start IS NOT NULL);
