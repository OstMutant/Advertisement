package org.ost.auth.server.cimd;

/** The client metadata document could not be fetched: connection, timeout, blocked address, a status other than 200 or too large a body. */
public class CimdFetchException extends RuntimeException {

    public CimdFetchException(String message) {
        super(message);
    }

    public CimdFetchException(String message, Throwable cause) {
        super(message, cause);
    }
}
