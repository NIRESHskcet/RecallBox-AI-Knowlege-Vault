package com.recallbox.extraction;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import org.apache.hc.client5.http.DnsResolver;

/**
 * Resolves host names for the HTTP client and REFUSES any name that maps to a blocked address. Because the HTTP client connects to exactly
 * the addresses returned here, validation happens at connection time (defeats DNS rebinding between a pre-check and the connect).
 */
public class SafeDnsResolver implements DnsResolver {

    private final boolean allowPrivate;

    public SafeDnsResolver(boolean allowPrivate) { this.allowPrivate = allowPrivate; }

    @Override
    public InetAddress[] resolve(String host) throws UnknownHostException {
        InetAddress[] all = InetAddress.getAllByName(host);
        if (allowPrivate) return all;
        List<InetAddress> ok = new ArrayList<>();
        for (InetAddress a : all) {
            if (SsrfGuard.isBlocked(a)) {
                throw new UnknownHostException("Refusing to connect to a non-public address for host " + host);
            }
            ok.add(a);
        }
        return ok.toArray(new InetAddress[0]);
    }

    @Override
    public String resolveCanonicalHostname(String host) throws UnknownHostException {
        return InetAddress.getByName(host).getCanonicalHostName();
    }
}
