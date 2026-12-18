package com.health.apigateway.rules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateRulesTest {

    private final RateRules rules = RateRules.standard(5, 30, 20);

    @Test
    void aRefillRequestMatchesTheRefillRule() {
        RateRule rule = rules.match("POST", "/api/v1/fills/refill-requests").orElseThrow();
        assertEquals("refill", rule.name());
        assertEquals(5, rule.limit());
        assertEquals(RateRule.Subject.USER, rule.subject());
    }

    @Test
    void searchesMatchByPrefixAndLoginIsCountedPerAddress() {
        assertEquals("search", rules.match("GET", "/api/v1/search/pharmacies").orElseThrow().name());
        RateRule login = rules.match("POST", "/api/v1/auth/login").orElseThrow();
        assertEquals(RateRule.Subject.IP, login.subject());
    }

    @Test
    void otherCallsHaveNoLimit() {
        assertTrue(rules.match("GET", "/api/v1/fills/refill-requests").isEmpty());
        assertTrue(rules.match("GET", "/api/v1/fills").isEmpty());
        assertTrue(rules.match("POST", "/api/v1/search/pharmacies").isEmpty());
        assertTrue(rules.match("GET", "/api/v1/searching").isEmpty());
        assertTrue(rules.match("GET", "/api/v1/patients/me").isEmpty());
    }

    @Test
    void theSixthRefillRequestInAnHourIsRefused() {
        RateRule rule = rules.match("POST", "/api/v1/fills/refill-requests").orElseThrow();
        long now = 1_800_000_000L;
        for (int count = 1; count <= 5; count++) {
            assertTrue(rule.decide(count, now).allowed(), "call " + count);
        }
        RateDecision sixth = rule.decide(6, now);
        assertFalse(sixth.allowed());
        assertEquals(6, sixth.count());
        assertEquals(5, sixth.limit());
    }

    @Test
    void the31stSearchInAMinuteIsRefused() {
        RateRule rule = rules.match("GET", "/api/v1/search/pharmacies").orElseThrow();
        assertTrue(rule.decide(30, 1_800_000_000L).allowed());
        assertFalse(rule.decide(31, 1_800_000_000L).allowed());
    }

    @Test
    void retryAfterIsTheTimeLeftInTheWindow() {
        RateRule search = rules.match("GET", "/api/v1/search/pharmacies").orElseThrow();
        // 1_800_000_000 is a whole number of minutes (30,000,000), so the window has just started: 60 seconds left.
        assertEquals(60, search.decide(31, 1_800_000_000L).retryAfterSeconds());
        assertEquals(45, search.decide(31, 1_800_000_015L).retryAfterSeconds());
        assertEquals(1, search.decide(31, 1_800_000_059L).retryAfterSeconds());
    }

    @Test
    void eachPersonAndEachWindowHasItsOwnCounter() {
        RateRule search = rules.match("GET", "/api/v1/search/pharmacies").orElseThrow();
        long now = 1_800_000_000L;
        assertEquals("rl:search:p1:30000000", search.key("p1", now));
        assertEquals("rl:search:p1:30000000", search.key("p1", now + 59));
        assertEquals("rl:search:p1:30000001", search.key("p1", now + 60));
        assertFalse(search.key("p1", now).equals(search.key("p2", now)));
    }

    @Test
    void aCallerCountsUnderThePatientIdWhenThereIsOne() {
        assertEquals("pat-1", new Caller("user-1", "PATIENT", "pat-1").rateKey());
        assertEquals("user-2", new Caller("user-2", "PHARMACY", null).rateKey());
    }
}
