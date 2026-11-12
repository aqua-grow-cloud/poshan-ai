package com.poshanai.platform;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * Application-generated primary keys: UUIDv7 (RFC 9562). The leading 48 bits are the creation time in
 * milliseconds, so new rows land at the end of the index and ids sort by creation.
 */
public final class Ids {

    private static final SecureRandom RANDOM = new SecureRandom();

    private Ids() {}

    public static UUID newId() {
        long millis = System.currentTimeMillis();
        long mostSignificant = (millis << 16) | 0x7000L | RANDOM.nextInt(0x1000);
        long leastSignificant = (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(mostSignificant, leastSignificant);
    }
}
