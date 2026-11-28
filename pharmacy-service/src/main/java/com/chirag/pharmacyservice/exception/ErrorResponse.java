package com.chirag.pharmacyservice.exception;

import java.time.Instant;

// The same five fields as the other services.
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path
) {}
