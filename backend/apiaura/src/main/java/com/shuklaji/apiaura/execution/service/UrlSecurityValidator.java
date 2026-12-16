package com.shuklaji.apiaura.execution.service;

import com.shuklaji.apiaura.common.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * Validates outbound HTTP targets against scheme restrictions and SSRF internal network ranges.
 */
@Component
public class UrlSecurityValidator {

    private static final String CLOUD_METADATA_IP = "169.254.169.254";

    private final boolean allowLocalDevelopment;

    public UrlSecurityValidator(
            @Value("${security.execution.allow-local-development:true}") boolean allowLocalDevelopment
    ) {
        this.allowLocalDevelopment = allowLocalDevelopment;
    }

    public void validate(URI uri) {
        if (uri == null) {
            throw new BadRequestException("Target URL is required");
        }
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new BadRequestException("Only http and https URLs are supported");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BadRequestException("Target URL must specify a valid host");
        }

        String normalizedHost = host.toLowerCase(Locale.ROOT);
        if (CLOUD_METADATA_IP.equals(normalizedHost)) {
            throw new BadRequestException("Target host is blocked by SSRF security policy");
        }

        if (allowLocalDevelopment) {
            return;
        }

        if ("localhost".equals(normalizedHost)
                || normalizedHost.endsWith(".localhost")
                || normalizedHost.endsWith(".local")
                || "0.0.0.0".equals(normalizedHost)
                || "::1".equals(normalizedHost)
                || "[::1]".equals(normalizedHost)) {
            throw new BadRequestException("Local and private target hosts are blocked in production execution mode");
        }

        try {
            InetAddress[] addresses = InetAddress.getAllByName(normalizedHost);
            if (addresses.length == 0) {
                throw new BadRequestException("Unable to resolve target host: " + normalizedHost);
            }
            for (InetAddress address : addresses) {
                if (isBlockedAddress(address)) {
                    throw new BadRequestException(
                            "Target host resolves to a restricted internal or private network address"
                    );
                }
            }
        } catch (UnknownHostException ex) {
            throw new BadRequestException("Unable to resolve target host: " + normalizedHost);
        }
    }

    private boolean isBlockedAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }

        byte[] raw = address.getAddress();
        if (raw.length == 4) {
            int first = raw[0] & 0xFF;
            int second = raw[1] & 0xFF;
            // Carrier-grade NAT 100.64.0.0/10
            if (first == 100 && (second & 0xC0) == 64) {
                return true;
            }
            // "This" network 0.0.0.0/8
            return first == 0;
        }

        if (address instanceof Inet6Address && raw.length == 16) {
            // Unique local IPv6 fc00::/7
            return (raw[0] & 0xFE) == 0xFC;
        }

        return false;
    }
}
