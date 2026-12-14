package org.ost.platform.counter;

import lombok.NonNull;

/** Counts events per key; a key's count starts at its first increment and ends when its window is over. */
public interface Counter {

    /** The current count of the key, 0 when it has none. */
    int count(@NonNull String key);

    /** Adds one to the count of the key and returns the new count. */
    int increment(@NonNull String key);

    /** Adds one and returns true while the count is below {@code maximum}, which is at least 1; returns false and adds nothing once it reached it. */
    boolean tryIncrement(@NonNull String key, int maximum);

    /** Forgets the count of the key. */
    void clear(@NonNull String key);
}
