-- A recipe is a meal, a drink, a snack option (to eat when hungry, often one food and no steps) or a side dish.
-- Additive: the previous release inserts recipes without a kind, which the default covers.
ALTER TABLE catalogue.recipe
    ADD COLUMN kind TEXT NOT NULL DEFAULT 'MEAL' CHECK (kind IN ('MEAL', 'DRINK', 'SNACK_OPTION', 'SIDE_DISH'));
