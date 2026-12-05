package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.ost.auth.server.cimd.CimdAddressPolicy;

import java.net.InetAddress;

import static org.assertj.core.api.Assertions.assertThat;

/** Pure unit test for {@link CimdAddressPolicy}: IP literals only, no DNS, no Spring context. */
class CimdAddressPolicyTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254", "0.0.0.0", "0.1.2.3",
            "224.0.0.1", "100.64.0.1", "100.127.255.255", "::1", "fe80::1", "fc00::1", "fd12::1", "::ffff:10.0.0.1",
            "192.0.0.5", "198.18.0.1", "198.19.255.1", "240.0.0.1", "255.255.255.255",
            "64:ff9b::a9fe:a9fe", "64:ff9b::7f00:1", "2002:a00:1::", "2002:a9fe:a9fe::", "::a00:1"
    })
    void isBlocked_nonPublicAddress_isTrue(String literal) throws Exception {
        assertThat(new CimdAddressPolicy(false).isBlocked(InetAddress.getByName(literal))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"8.8.8.8", "93.184.216.34", "100.63.255.255", "100.128.0.1", "2606:4700:4700::1111",
            "192.0.1.1", "198.17.255.255", "198.20.0.1", "223.255.255.255", "64:ff9b::808:808", "2002:808:808::"})
    void isBlocked_publicAddress_isFalse(String literal) throws Exception {
        assertThat(new CimdAddressPolicy(false).isBlocked(InetAddress.getByName(literal))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "::1"})
    void isBlocked_loopbackAllowed_isFalse(String literal) throws Exception {
        assertThat(new CimdAddressPolicy(true).isBlocked(InetAddress.getByName(literal))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"10.0.0.1", "169.254.169.254"})
    void isBlocked_loopbackAllowedButPrivateStillBlocked_isTrue(String literal) throws Exception {
        assertThat(new CimdAddressPolicy(true).isBlocked(InetAddress.getByName(literal))).isTrue();
    }
}
