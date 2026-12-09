package org.ost.platform.counter;

import lombok.NonNull;

/** Counts events per key; a key's count starts at its first increment and ends when its window is over. */
public interface Counter {

    /** The current count of the key, 0 when it has none. */
    int count(@NonNull String key);

    /** Adds one to the count of the key and returns the new count. */
    int increment(@NonNull String key);

    /** Forgets the count of the key. */
    void clear(@NonNull String key);
}
