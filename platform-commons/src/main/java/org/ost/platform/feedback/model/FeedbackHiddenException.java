package org.ost.platform.feedback.model;

/** Thrown when a review or reply is edited or deleted while moderation hides it, so HTTP mapping can tell it apart from an unexpected-state bug. */
public class FeedbackHiddenException extends RuntimeException {

    public FeedbackHiddenException(String message) {
        super(message);
    }
}
