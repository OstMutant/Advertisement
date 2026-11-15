package org.ost.advertisement.fixture;

/** Fixture in a starter package that depends only on a class of its own starter package. */
public class OwnStarterCompliantFixture {

    public OwnStarterHelperFixture helper() {
        return new OwnStarterHelperFixture();
    }
}
