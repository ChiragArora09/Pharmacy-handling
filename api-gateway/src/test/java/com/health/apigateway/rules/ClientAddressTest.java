package com.health.apigateway.rules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientAddressTest {

    @Test
    void theConnectionAddressIsUsedWhenForwardedForIsNotTrusted() {
        assertEquals("172.18.0.9", ClientAddress.of("203.0.113.7", "172.18.0.9", false));
    }

    @Test
    void theFirstForwardedAddressIsUsedWhenTrusted() {
        assertEquals("203.0.113.7", ClientAddress.of("203.0.113.7, 10.0.0.2", "172.18.0.9", true));
    }

    @Test
    void anIpv6AddressIsAccepted() {
        assertEquals("2001:db8::1", ClientAddress.of("2001:db8::1", "172.18.0.9", true));
    }

    @Test
    void aMissingOrBlankHeaderFallsBackToTheConnection() {
        assertEquals("172.18.0.9", ClientAddress.of(null, "172.18.0.9", true));
        assertEquals("172.18.0.9", ClientAddress.of("  ", "172.18.0.9", true));
    }

    @Test
    void anOddHeaderValueIsIgnored() {
        assertEquals("172.18.0.9", ClientAddress.of("<script>alert(1)</script>", "172.18.0.9", true));
        assertEquals("172.18.0.9", ClientAddress.of("a".repeat(100), "172.18.0.9", true));
    }

    @Test
    void withNoAddressAtAllTheAnswerIsUnknown() {
        assertEquals("unknown", ClientAddress.of(null, null, true));
        assertEquals("unknown", ClientAddress.of(null, " ", false));
    }
}
