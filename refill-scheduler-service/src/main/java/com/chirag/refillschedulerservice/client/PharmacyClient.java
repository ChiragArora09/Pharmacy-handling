package com.chirag.refillschedulerservice.client;

import java.util.Optional;
import java.util.UUID;

// The pharmacy name and phone for the message. An interface, so tests can use a fake.
public interface PharmacyClient {

    // Empty when there is no such pharmacy. Throws ServiceUnavailableException when pharmacy-service gives no usable answer.
    Optional<PharmacyInfo> find(UUID pharmacyId);

    record PharmacyInfo(UUID pharmacyId, String name, String phone) {
    }
}
