package org.ost.auth.server.resource;

/** A requested resource indicator that this server cannot issue a pass for. */
public class InvalidResourceException extends RuntimeException {

    public InvalidResourceException(String message) {
        super(message);
    }
}
