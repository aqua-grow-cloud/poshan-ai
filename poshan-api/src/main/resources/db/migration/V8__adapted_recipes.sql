-- Milestone 4, part 4: private adapted recipes. An adapted recipe is a variant of a catalogue recipe made for one
-- person (an ingredient they avoid swapped or left out). It lives in the recipe table next to the knowledge-base
-- recipes, and belongs to exactly one person: the new columns say whose, and the check below makes it impossible to
-- have a half-owned row. Additive: the previous release writes only knowledge-base rows, which these changes allow.
ALTER TABLE catalogue.recipe
    ADD COLUMN parent_recipe_id UUID REFERENCES catalogue.recipe (id),
    ADD COLUMN owner_user_id    UUID REFERENCES identity.user_account (id),
    ADD COLUMN family_group_id  UUID REFERENCES family.family_group (id);

ALTER TABLE catalogue.recipe DROP CONSTRAINT recipe_origin_check;
ALTER TABLE catalogue.recipe
    ADD CONSTRAINT recipe_origin_check CHECK (origin IN ('KNOWLEDGE_BASE', 'AI_ADAPTED')),
    ADD CONSTRAINT recipe_origin_owner CHECK (
        (origin = 'KNOWLEDGE_BASE'
            AND parent_recipe_id IS NULL AND owner_user_id IS NULL AND family_group_id IS NULL)
        OR (origin = 'AI_ADAPTED'
            AND parent_recipe_id IS NOT NULL AND owner_user_id IS NOT NULL AND family_group_id IS NOT NULL));

CREATE INDEX recipe_owner ON catalogue.recipe (owner_user_id) WHERE owner_user_id IS NOT NULL;
-- One adapted version of a catalogue recipe per person.
CREATE UNIQUE INDEX recipe_one_adaptation_per_parent ON catalogue.recipe (owner_user_id, parent_recipe_id)
    WHERE origin = 'AI_ADAPTED';
CREATE INDEX recipe_parent ON catalogue.recipe (parent_recipe_id) WHERE parent_recipe_id IS NOT NULL;
