package org.ost.auth.server.cimd;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

/** Resolves a host at connect time and drops every blocked address, so a rebinding host cannot reach an internal one; no address left is a failure. */
@RequiredArgsConstructor
public class CimdDnsResolver implements DnsResolver {

    private final CimdAddressPolicy addressPolicy;

    @Override
    public InetAddress[] resolve(@NonNull String host) throws UnknownHostException {
        InetAddress[] allowed = Arrays.stream(SystemDefaultDnsResolver.INSTANCE.resolve(host))
                .filter(address -> !addressPolicy.isBlocked(address))
                .toArray(InetAddress[]::new);
        if (allowed.length == 0) {
            throw new UnknownHostException("No allowed address for the host");
        }
        return allowed;
    }

    @Override
    public String resolveCanonicalHostname(@NonNull String host) throws UnknownHostException {
        return SystemDefaultDnsResolver.INSTANCE.resolveCanonicalHostname(host);
    }
}
