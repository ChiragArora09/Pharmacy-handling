package com.health.pharmacyservice.dto.response;

// How many events were queued by "send everything again".
public record RepublishResponse(int pharmacies, int stockRows) {
}
