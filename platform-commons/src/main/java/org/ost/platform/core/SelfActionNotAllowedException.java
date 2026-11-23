package org.ost.platform.core;

/** Thrown when a user takes a moderation-adjacent action on their own content; a distinct type so callers need not match message text. */
public class SelfActionNotAllowedException extends RuntimeException {

    public SelfActionNotAllowedException(String message) {
        super(message);
    }
}
