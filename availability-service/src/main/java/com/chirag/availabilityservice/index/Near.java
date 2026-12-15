package com.chirag.availabilityservice.index;

import java.util.UUID;

// One pharmacy found by a radius query, with its straight-line distance in km.
public record Near(UUID pharmacyId, double distanceKm) {
}
