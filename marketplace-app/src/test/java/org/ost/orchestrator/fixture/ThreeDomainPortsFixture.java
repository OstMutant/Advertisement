package org.ost.orchestrator.fixture;

import org.ost.platform.advertisement.spi.AdvertisementPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.taxon.spi.TaxonPort;
import org.ost.platform.user.spi.UserPort;

/** Orchestrator fixture holding three domain port factories. */
public class ThreeDomainPortsFixture {

    private ComponentFactory<AdvertisementPort> advertisementPort;
    private ComponentFactory<UserPort> userPort;
    private ComponentFactory<TaxonPort> taxonPort;
}
