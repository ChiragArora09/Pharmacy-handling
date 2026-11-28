package com.chirag.pharmacyservice.client;

import com.chirag.pharmacyservice.exception.PrescriptionServiceUnavailableException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;

// A circuit breaker in plain Java. It protects pharmacy-service when prescription-service is down:
//
//   CLOSED     calls go through. Each failure is counted; a success resets the count.
//   OPEN       after failureThreshold failures in a row, calls are refused at once (no waiting for a
//              timeout) for openFor.
//   HALF-OPEN  when openFor has passed, the next call goes through as a test. If it works the breaker
//              closes. If it fails the breaker opens again.
//
// Only "the service did not answer" counts as a failure. A 404 or a 400 from prescription-service
// means it is alive, so it does not count.
public class SimpleCircuitBreaker {

    private final int failureThreshold;
    private final Duration openFor;
    private final Clock clock;

    private int failures;
    private Instant openUntil;

    public SimpleCircuitBreaker(int failureThreshold, Duration openFor, Clock clock) {
        this.failureThreshold = failureThreshold;
        this.openFor = openFor;
        this.clock = clock;
    }

    public <T> T call(Supplier<T> action) {
        beforeCall();
        T result;
        try {
            result = action.get();
        } catch (PrescriptionServiceUnavailableException e) {
            recordFailure();
            throw e;
        } catch (RuntimeException e) {
            // The service answered (with a refusal), so it is alive.
            recordSuccess();
            throw e;
        }
        recordSuccess();
        return result;
    }

    public synchronized boolean isOpen() {
        return openUntil != null && clock.instant().isBefore(openUntil);
    }

    private synchronized void beforeCall() {
        if (isOpen()) {
            throw new PrescriptionServiceUnavailableException(
                    "The circuit breaker is open: prescription-service failed " + failureThreshold + " times in a row");
        }
        // Past openUntil: this call is the half-open test call.
    }

    private synchronized void recordSuccess() {
        failures = 0;
        openUntil = null;
    }

    private synchronized void recordFailure() {
        failures++;
        // In the half-open test a single failure is enough to open again.
        if (failures >= failureThreshold) {
            openUntil = clock.instant().plus(openFor);
        }
    }
}
