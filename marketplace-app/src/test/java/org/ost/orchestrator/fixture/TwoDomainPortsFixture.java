package org.ost.orchestrator.fixture;

import org.ost.platform.advertisement.spi.AdvertisementPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.user.spi.UserPort;

/** Orchestrator fixture holding two domain port factories. */
public class TwoDomainPortsFixture {

    private ComponentFactory<AdvertisementPort> advertisementPort;
    private ComponentFactory<UserPort> userPort;
}
