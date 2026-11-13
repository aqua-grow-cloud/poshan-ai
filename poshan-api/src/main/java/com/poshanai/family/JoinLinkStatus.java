package com.poshanai.family;

/** What the join page can tell a visitor about a link. UNKNOWN covers links that never existed. */
public enum JoinLinkStatus {
    VALID,
    EXPIRED,
    USED,
    REVOKED,
    UNKNOWN
}
