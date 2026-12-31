package com.pranobkalita.e2e.core.util;

import java.util.UUID;

/**
 * Centralized unique identifier generators to guarantee test isolation across
 * persistent dev/staging environments.
 */
public final class IdGenerator {

    private static final int ISO_20022_MAX_LENGTH = 35;

    private IdGenerator() {
    }

    public static String requestId(String prefix) {
        return cleanPrefix(prefix, "req") + "-" + UUID.randomUUID();
    }

    public static String idempotencyKey(String prefix) {
        return cleanPrefix(prefix, "idem") + "-" + UUID.randomUUID();
    }

    public static String externalRef(String prefix) {
        return cleanPrefix(prefix, "ref") + "-" + UUID.randomUUID();
    }

    public static String uniqueEmail(String prefix) {
        String compactUuid = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String safePrefix = cleanPrefix(prefix, "user").toLowerCase().replaceAll("[^a-z0-9._-]", "-");
        return safePrefix + "-" + compactUuid + "@e2e.local";
    }

    /**
     * Generates a unique username matching {@code ^[a-zA-Z0-9._-]{3,30}$}.
     */
    public static String uniqueUsername(String prefix) {
        String compactUuid = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String safePrefix = cleanPrefix(prefix, "usr").toLowerCase().replaceAll("[^a-z0-9._-]", "");
        int maxPrefixLen = Math.min(safePrefix.length(), 15);
        return safePrefix.substring(0, maxPrefixLen) + "." + compactUuid;
    }

    /**
     * Generates a unique ISO-20022-compatible {@code endToEndId} (max 35 characters).
     */
    public static String endToEndId(String prefix) {
        String compactUuid = UUID.randomUUID().toString().replace("-", "");
        String safePrefix = cleanPrefix(prefix, "e2e");
        int maxPrefixLen = Math.min(safePrefix.length(), 14);
        String candidate = safePrefix.substring(0, maxPrefixLen) + "-" + compactUuid;
        return candidate.substring(0, Math.min(candidate.length(), ISO_20022_MAX_LENGTH));
    }

    private static String cleanPrefix(String prefix, String fallback) {
        return (prefix == null || prefix.isBlank()) ? fallback : prefix.trim();
    }
}
