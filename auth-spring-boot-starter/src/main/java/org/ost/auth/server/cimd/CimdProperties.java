package org.ost.auth.server.cimd;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings of the client metadata document lookup under marketplace.auth.cimd; loopback addresses and plain http are allowed only for tests. */
@ConfigurationProperties(prefix = "marketplace.auth.cimd")
public record CimdProperties(@DefaultValue("false") boolean allowLoopback) {
}
