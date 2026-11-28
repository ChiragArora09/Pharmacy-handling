package com.chirag.pharmacyservice.client;

import com.chirag.pharmacyservice.exception.PrescriptionRejectedException;
import com.chirag.pharmacyservice.exception.PrescriptionServiceUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SimpleCircuitBreakerTest {

    // A clock the test can move forward.
    static class MovingClock extends Clock {
        private Instant now = Instant.parse("2026-11-27T04:30:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private MovingClock clock;
    private SimpleCircuitBreaker breaker;
    private AtomicInteger calls;

    @BeforeEach
    void setUp() {
        clock = new MovingClock();
        breaker = new SimpleCircuitBreaker(3, Duration.ofSeconds(30), clock);
        calls = new AtomicInteger();
    }

    private void failOnce() {
        assertThatThrownBy(() -> breaker.call(() -> {
            calls.incrementAndGet();
            throw new PrescriptionServiceUnavailableException("down");
        })).isInstanceOf(PrescriptionServiceUnavailableException.class);
    }

    @Test
    void aWorkingCall_returnsItsResult() {
        assertThat(breaker.call(() -> "ok")).isEqualTo("ok");
        assertThat(breaker.isOpen()).isFalse();
    }

    @Test
    void twoFailures_doNotOpenIt() {
        failOnce();
        failOnce();
        assertThat(breaker.isOpen()).isFalse();
        assertThat(breaker.call(() -> "still calling")).isEqualTo("still calling");
    }

    @Test
    void threeFailuresInARow_openIt_andTheNextCallIsNotEvenTried() {
        failOnce();
        failOnce();
        failOnce();
        assertThat(breaker.isOpen()).isTrue();

        assertThatThrownBy(() -> breaker.call(() -> {
            calls.incrementAndGet();
            return "never";
        })).isInstanceOf(PrescriptionServiceUnavailableException.class).hasMessageContaining("circuit breaker is open");
        assertThat(calls.get()).isEqualTo(3);
    }

    @Test
    void aSuccessInTheMiddle_resetsTheCount() {
        failOnce();
        failOnce();
        breaker.call(() -> "ok");
        failOnce();
        failOnce();
        assertThat(breaker.isOpen()).isFalse();
    }

    @Test
    void afterTheWait_oneTestCallGoesThrough_andASuccessClosesIt() {
        failOnce();
        failOnce();
        failOnce();
        clock.advance(Duration.ofSeconds(31));

        assertThat(breaker.isOpen()).isFalse();
        assertThat(breaker.call(() -> "back")).isEqualTo("back");
        failOnce();
        assertThat(breaker.isOpen()).isFalse(); // the count started again from zero
    }

    @Test
    void aFailedTestCall_opensItAgainAtOnce() {
        failOnce();
        failOnce();
        failOnce();
        clock.advance(Duration.ofSeconds(31));

        failOnce();
        assertThat(breaker.isOpen()).isTrue();
    }

    @Test
    void aRefusal_meansTheServiceIsAlive_soItIsNotAFailure() {
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> breaker.call(() -> {
                throw new PrescriptionRejectedException("cancelled");
            })).isInstanceOf(PrescriptionRejectedException.class);
        }
        assertThat(breaker.isOpen()).isFalse();
    }
}
