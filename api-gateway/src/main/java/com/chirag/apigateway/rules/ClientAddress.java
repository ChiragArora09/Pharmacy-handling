package com.chirag.apigateway.rules;

import java.util.regex.Pattern;

// Which address a call really came from.
// Straight from a browser the answer is the connection's own address. Behind a proxy (the web app's nginx, or Azure's
// front door) that address is always the proxy's, so one person's 20 logins a minute would be shared by everybody.
// A proxy writes the caller's address in the X-Forwarded-For header. That header is believed ONLY when the setting
// trust-forwarded-for is on, which must be done only when the proxy is the one and only way in (the proxy sets the
// header itself and the gateway port is not open to the world). Otherwise anyone could write a fake header and escape the limit.
public final class ClientAddress {

    // An IPv4 or IPv6 address: only hex digits, dots and colons, at most 45 characters. Anything else is ignored.
    private static final Pattern LOOKS_LIKE_AN_ADDRESS = Pattern.compile("^[0-9a-fA-F:.]{2,45}$");

    private ClientAddress() {
    }

    public static String of(String forwardedFor, String connectionAddress, boolean trustForwardedFor) {
        if (trustForwardedFor && forwardedFor != null && !forwardedFor.isBlank()) {
            // "client, proxy1, proxy2": the first one is the client.
            String first = forwardedFor.split(",")[0].trim();
            if (LOOKS_LIKE_AN_ADDRESS.matcher(first).matches()) {
                return first;
            }
        }
        return connectionAddress == null || connectionAddress.isBlank() ? "unknown" : connectionAddress;
    }
}
