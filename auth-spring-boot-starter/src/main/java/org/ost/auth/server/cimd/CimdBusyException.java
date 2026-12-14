package org.ost.auth.server.cimd;

/** Every fetch permit was taken, so this document was not asked for at all and nothing was learnt about its address. */
public class CimdBusyException extends CimdFetchException {

    public CimdBusyException(String message) {
        super(message);
    }
}
