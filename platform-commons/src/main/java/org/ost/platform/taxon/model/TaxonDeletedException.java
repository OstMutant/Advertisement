package org.ost.platform.taxon.model;

/** Thrown when a taxon that is soft-deleted is edited, so HTTP mapping can tell it apart from an unexpected-state bug. */
public class TaxonDeletedException extends RuntimeException {

    public TaxonDeletedException(String message) {
        super(message);
    }
}
