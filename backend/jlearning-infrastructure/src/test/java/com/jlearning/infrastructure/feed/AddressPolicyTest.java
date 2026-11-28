package com.jlearning.infrastructure.feed;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.assertj.core.api.Assertions.assertThat;

class AddressPolicyTest {

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254",
            "0.0.0.0", "100.64.0.1", "224.0.0.1", "255.255.255.255", "::1", "fe80::1", "fd00::1",
            "::ffff:127.0.0.1", "::ffff:10.0.0.1", "::127.0.0.1"})
    void blocksPrivateLoopbackAndLinkLocal(String ip) throws UnknownHostException {
        assertThat(AddressPolicy.isPublic(InetAddress.getByName(ip))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"8.8.8.8", "142.250.80.46", "2607:f8b0:4005:80a::200e"})
    void allowsPublicAddresses(String ip) throws UnknownHostException {
        assertThat(AddressPolicy.isPublic(InetAddress.getByName(ip))).isTrue();
    }
}
