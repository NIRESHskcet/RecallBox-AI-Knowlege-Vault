package com.recallbox.extraction;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;

/** Classifies addresses a server-side fetch must never connect to (loopback, private, link-local, metadata, reserved ranges). */
public final class SsrfGuard {

    private SsrfGuard() { }

    public static boolean isBlocked(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress() || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (a instanceof Inet4Address) return blockedV4(b);
        if (a instanceof Inet6Address) return blockedV6(b);
        return true;
    }

    private static boolean blockedV4(byte[] b) {
        int b0 = b[0] & 0xff;
        int b1 = b[1] & 0xff;
        int b2 = b[2] & 0xff;
        if (b0 == 0) return true;                                   // 0.0.0.0/8
        if (b0 == 10) return true;                                  // 10.0.0.0/8
        if (b0 == 100 && b1 >= 64 && b1 <= 127) return true;       // 100.64.0.0/10 carrier-grade NAT
        if (b0 == 127) return true;                                 // loopback
        if (b0 == 169 && b1 == 254) return true;                   // link-local incl. cloud metadata 169.254.169.254
        if (b0 == 172 && b1 >= 16 && b1 <= 31) return true;        // 172.16.0.0/12
        if (b0 == 192 && b1 == 0 && b2 == 0) return true;          // 192.0.0.0/24 IETF protocol assignments
        if (b0 == 192 && b1 == 0 && b2 == 2) return true;          // TEST-NET-1
        if (b0 == 192 && b1 == 168) return true;                    // 192.168.0.0/16
        if (b0 == 198 && (b1 == 18 || b1 == 19)) return true;      // 198.18.0.0/15 benchmarking
        if (b0 == 198 && b1 == 51 && b2 == 100) return true;       // TEST-NET-2
        if (b0 == 203 && b1 == 0 && b2 == 113) return true;        // TEST-NET-3
        return b0 >= 224;                                           // multicast + reserved 240/4 + broadcast
    }

    private static boolean blockedV6(byte[] b) {
        boolean allZeroPrefix = true;
        for (int i = 0; i < 10; i++) if (b[i] != 0) { allZeroPrefix = false; break; }
        if (allZeroPrefix && b[10] == (byte) 0xff && b[11] == (byte) 0xff) {          // IPv4-mapped ::ffff:a.b.c.d
            return blockedV4(new byte[] {b[12], b[13], b[14], b[15]});
        }
        int b0 = b[0] & 0xff;
        int b1 = b[1] & 0xff;
        if ((b0 & 0xfe) == 0xfc) return true;                       // fc00::/7 unique local
        if (b0 == 0xfe && (b1 & 0xc0) == 0x80) return true;        // fe80::/10 link-local
        if (b0 == 0x20 && b1 == 0x01 && b[2] == 0x0d && (b[3] & 0xff) == 0xb8) return true;   // 2001:db8::/32 documentation
        if (b0 == 0x20 && b1 == 0x01 && b[2] == 0 && b[3] == 0) return true;                   // 2001::/32 Teredo
        if (b0 == 0x20 && b1 == 0x02) return true;                  // 2002::/16 6to4 (embeds an IPv4 address we do not unwrap)
        if (b0 == 0x00 && b1 == 0x64 && (b[2] & 0xff) == 0xff && (b[3] & 0xff) == 0x9b) return true;   // 64:ff9b::/96 NAT64
        boolean allZero = true;
        for (byte x : b) if (x != 0) { allZero = false; break; }
        return allZero;                                             // ::
    }
}
