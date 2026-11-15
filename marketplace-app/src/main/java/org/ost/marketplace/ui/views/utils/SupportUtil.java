package org.ost.marketplace.ui.views.utils;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Parsing helpers that map blank input to null. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class SupportUtil {

    /** Parses a whole number to Long; returns null for blank or non-whole input such as "123.99", so callers needing that distinction must check parseability separately. */
    public static Long toLongOrNull(String value) {
        String trimmed = nullIfBlank(value);
        if (trimmed == null) return null;
        try {
            return Long.parseLong(trimmed);
        } catch (NumberFormatException _) {
            return null;
        }
    }

    /** Returns the trimmed string, or null if it is null or blank. */
    public static String nullIfBlank(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
