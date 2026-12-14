package org.ost.platform.core;

/** Thrown when a write conflicts with a newer row version or a row deleted since it was read; a project-owned type, not a persistence exception. */
public class StaleWriteException extends RuntimeException {

    public StaleWriteException(String message) {
        super(message);
    }

    public StaleWriteException(String message, Throwable cause) {
        super(message, cause);
    }
}
