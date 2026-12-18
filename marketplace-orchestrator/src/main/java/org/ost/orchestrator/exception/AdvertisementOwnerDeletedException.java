package org.ost.orchestrator.exception;

/** Thrown when a deleted advertisement cannot be restored because its owner's account is deleted. */
public class AdvertisementOwnerDeletedException extends RuntimeException {

    public AdvertisementOwnerDeletedException(String message) {
        super(message);
    }
}
