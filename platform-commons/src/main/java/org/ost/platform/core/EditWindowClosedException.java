package org.ost.platform.core;

/** Thrown when an edit or delete falls after the entity's edit window; a distinct type so callers need not match message text. */
public class EditWindowClosedException extends RuntimeException {

    public EditWindowClosedException(String message) {
        super(message);
    }
}
