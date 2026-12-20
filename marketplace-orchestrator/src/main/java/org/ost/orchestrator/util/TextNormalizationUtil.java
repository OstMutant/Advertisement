package org.ost.orchestrator.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;

/** Normalizes single-line text: the whitespace at its ends is stripped, the inner whitespace is kept. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TextNormalizationUtil {

    /** A required single-line text (a name, a title, an address) without the whitespace at its ends. */
    public static String stripEdges(@NonNull String value) {
        return value.strip();
    }

    /** The same for an optional text: absent stays absent. */
    public static String stripEdgesOrNull(String value) {
        return value == null ? null : value.strip();
    }
}
