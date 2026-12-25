package com.recallbox.extraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.net.UnknownHostException;
import org.junit.jupiter.api.Test;

class SsrfGuardTest {

    @Test
    void blocksPrivateLoopbackLinkLocalAndReservedRanges() throws Exception {
        for (String ip : new String[] {"127.0.0.1", "10.1.2.3", "172.16.0.1", "172.31.255.255", "192.168.1.1", "169.254.169.254", "100.64.0.1", "0.0.0.0",
                "198.18.0.1", "224.0.0.1", "255.255.255.255", "::1", "::", "fe80::1", "fc00::1", "fd12:3456::1", "::ffff:10.0.0.1", "::ffff:127.0.0.1", "2002::1"}) {
            assertThat(SsrfGuard.isBlocked(InetAddress.getByName(ip))).as(ip).isTrue();
        }
    }

    @Test
    void allowsPublicAddresses() throws Exception {
        for (String ip : new String[] {"8.8.8.8", "1.1.1.1", "93.184.216.34", "172.32.0.1", "2606:4700:4700::1111"}) {
            assertThat(SsrfGuard.isBlocked(InetAddress.getByName(ip))).as(ip).isFalse();
        }
    }

    @Test
    void dnsResolverRefusesBlockedTargetsAtConnectTime() throws Exception {
        SafeDnsResolver strict = new SafeDnsResolver(false);
        assertThatThrownBy(() -> strict.resolve("127.0.0.1")).isInstanceOf(UnknownHostException.class);
        assertThatThrownBy(() -> strict.resolve("localhost")).isInstanceOf(UnknownHostException.class);
        assertThatThrownBy(() -> strict.resolve("169.254.169.254")).isInstanceOf(UnknownHostException.class);
        assertThat(new SafeDnsResolver(true).resolve("127.0.0.1")).isNotEmpty();
        assertThat(strict.resolve("8.8.8.8")).hasSize(1);
    }
}
