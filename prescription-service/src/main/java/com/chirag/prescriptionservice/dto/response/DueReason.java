package com.chirag.prescriptionservice.dto.response;

// Why a prescription is on the due list.
public enum DueReason {
    // A refill is left: remind the patient to request it.
    REFILL_DUE,
    // No refill is left, or the prescription has expired: the patient needs a new prescription from the doctor.
    RENEWAL_NEEDED
}
