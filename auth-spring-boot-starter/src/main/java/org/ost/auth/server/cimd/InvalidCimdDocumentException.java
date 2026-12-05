package org.ost.auth.server.cimd;

/** The client id URL or the client metadata document it points to breaks a rule; the message never carries the raw client id. */
public class InvalidCimdDocumentException extends RuntimeException {

    public InvalidCimdDocumentException(String message) {
        super(message);
    }

    public InvalidCimdDocumentException(String message, Throwable cause) {
        super(message, cause);
    }
}
