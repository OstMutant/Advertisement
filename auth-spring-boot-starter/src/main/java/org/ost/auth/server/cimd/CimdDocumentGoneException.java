package org.ost.auth.server.cimd;

/** The server of the client metadata document answered that the document is gone (404 or 410): the client was taken down, so no stored copy may stand in for it. */
public class CimdDocumentGoneException extends CimdFetchException {

    public CimdDocumentGoneException(String message) {
        super(message);
    }
}
