package org.ost.advertisement.fixture;

import org.ost.taxon.fixture.TaxonStarterTargetFixture;

/** Fixture in one starter package that depends on a class of a sibling starter package. */
public class SiblingStarterViolatingFixture {

    public TaxonStarterTargetFixture sibling() {
        return new TaxonStarterTargetFixture();
    }
}
