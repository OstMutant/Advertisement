package org.ost.platform.core;

/** Thrown when deleting or demoting an account would leave no active administrator; a distinct type so callers need not match message text. */
public class LastAdministratorException extends RuntimeException {

    public LastAdministratorException(String message) {
        super(message);
    }
}
