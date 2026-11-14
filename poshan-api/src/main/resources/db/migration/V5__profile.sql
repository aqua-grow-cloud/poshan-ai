-- Milestone 4, part 1: what a person likes and avoids. Personal data of one person, private to them: it is not
-- tenant data and carries no family id. No body data is stored (ADR 0010). Additive: the previous release
-- ignores these tables.
CREATE SCHEMA profile;

CREATE TABLE profile.food_profile (
    id                  UUID        PRIMARY KEY,
    user_id             UUID        NOT NULL REFERENCES identity.user_account (id),
    diet                TEXT        NOT NULL CHECK (diet IN ('ANY', 'VEGETARIAN', 'VEGAN')),
    max_cooking_minutes INTEGER     CHECK (max_cooking_minutes BETWEEN 5 AND 480),
    created_at          TIMESTAMPTZ NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL,
    version             BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT food_profile_user_key UNIQUE (user_id)
);

CREATE TABLE profile.profile_cuisine_preference (
    profile_id UUID NOT NULL REFERENCES profile.food_profile (id),
    cuisine    TEXT NOT NULL,
    PRIMARY KEY (profile_id, cuisine)
);

-- Exclusions are catalogue ingredient ids, never free text.
CREATE TABLE profile.profile_excluded_ingredient (
    profile_id    UUID NOT NULL REFERENCES profile.food_profile (id),
    ingredient_id UUID NOT NULL REFERENCES catalogue.ingredient (id),
    PRIMARY KEY (profile_id, ingredient_id)
);
CREATE INDEX profile_excluded_ingredient_ingredient ON profile.profile_excluded_ingredient (ingredient_id);
