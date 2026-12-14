package org.ost.auth.server.cimd;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Optional;

/** Decides which addresses a client metadata document may never be fetched from: loopback, private, link-local, unique-local, multicast, reserved and carrier-grade ones, and an IPv4 address carried inside an IPv6 one (NAT64, 6to4, IPv4-compatible) when that IPv4 address is blocked. */
@RequiredArgsConstructor
public class CimdAddressPolicy {

    private static final int UNIQUE_LOCAL_MASK = 0xFE;
    private static final int UNIQUE_LOCAL_PREFIX = 0xFC;
    private static final int IPV4_OCTETS = 4;
    private static final int IPV6_OCTETS = 16;
    private static final byte[] NAT64_PREFIX = {0x00, 0x64, (byte) 0xFF, (byte) 0x9B, 0, 0, 0, 0, 0, 0, 0, 0};
    private static final byte[] ZERO_PREFIX = new byte[12];

    private final boolean allowLoopback;

    public boolean isBlocked(@NonNull InetAddress address) {
        if (allowLoopback && address.isLoopbackAddress()) {
            return false;
        }
        return isBlockedAsGiven(address) || embeddedIpv4(address).map(this::isBlockedAsGiven).orElse(false);
    }

    private boolean isBlockedAsGiven(InetAddress address) {
        return address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()
                || isUniqueLocal(address) || isReservedIpv4(address);
    }

    private static boolean isUniqueLocal(InetAddress address) {
        return address instanceof Inet6Address && (address.getAddress()[0] & UNIQUE_LOCAL_MASK) == UNIQUE_LOCAL_PREFIX;
    }

    private static boolean isReservedIpv4(InetAddress address) {
        byte[] octets = address.getAddress();
        if (octets.length != IPV4_OCTETS) {
            return false;
        }
        int first = octets[0] & 0xFF;
        int second = octets[1] & 0xFF;
        int third = octets[2] & 0xFF;
        return first == 0
                || (first == 100 && (second & 0xC0) == 0x40)
                || (first == 192 && second == 0 && third == 0)
                || (first == 198 && (second & 0xFE) == 18)
                || (first & 0xF0) == 240;
    }

    private static Optional<InetAddress> embeddedIpv4(InetAddress address) {
        byte[] octets = address.getAddress();
        if (octets.length != IPV6_OCTETS) {
            return Optional.empty();
        }
        if (Arrays.equals(Arrays.copyOfRange(octets, 0, 12), NAT64_PREFIX) || Arrays.equals(Arrays.copyOfRange(octets, 0, 12), ZERO_PREFIX)) {
            return Optional.of(ipv4Of(octets, 12));
        }
        if (octets[0] == 0x20 && octets[1] == 0x02) {
            return Optional.of(ipv4Of(octets, 2));
        }
        return Optional.empty();
    }

    private static InetAddress ipv4Of(byte[] octets, int from) {
        try {
            return InetAddress.getByAddress(Arrays.copyOfRange(octets, from, from + IPV4_OCTETS));
        } catch (UnknownHostException e) {
            throw new IllegalStateException("Four octets are always an address", e);
        }
    }
}
