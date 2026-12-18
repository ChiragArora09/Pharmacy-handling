package com.health.refillschedulerservice.client;

import com.health.common.events.RefillDueEvent;

// Where the scheduler puts a refill-due event. An interface, so tests can use a fake.
public interface RefillDuePublisher {

    // Returns when Kafka has confirmed the event. Throws ServiceUnavailableException when Kafka does not take it
    // (down, slow). Sending the same prescription again on a later day is fine: notification-service sends each
    // stage of a reminder only once.
    void publish(RefillDueEvent event);
}
