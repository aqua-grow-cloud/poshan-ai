package com.poshanai.audit;

/** Every audited operation. Add a value here before auditing a new kind of action. */
public enum AuditAction {
    CONSENT_GRANTED,
    FAMILY_CREATED,
    INVITATION_CREATED,
    INVITATION_RENEWED,
    INVITATION_REVOKED,
    INVITATION_ACCEPTED,
    LOGIN_REFUSED,
    MEMBER_REMOVED,
    CATALOGUE_IMPORTED,
    INGREDIENT_STATUS_CHANGED,
    RECIPE_STATUS_CHANGED,
    PROFILE_UPDATED,
    PLAN_EDITED,
    PLAN_GENERATED,
    RECIPE_ADAPTED,
    ADAPTED_RECIPE_DELETED
}
