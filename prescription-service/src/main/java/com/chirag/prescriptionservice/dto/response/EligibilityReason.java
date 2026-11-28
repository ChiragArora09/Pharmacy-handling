package com.chirag.prescriptionservice.dto.response;

// The answer to "can this prescription be filled now?". ELIGIBLE means yes, the others say why not.
public enum EligibilityReason {
    ELIGIBLE,
    CANCELLED,
    EXPIRED,
    COMPLETED,
    NO_FILLS_LEFT,
    REFILL_ALREADY_REQUESTED
}
