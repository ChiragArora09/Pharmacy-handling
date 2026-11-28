package com.chirag.prescriptionservice.dto.response;

public enum FillType {
    // The first fill of a prescription. It does not use a refill.
    ORIGINAL,
    // Every later fill. Each one uses a refill.
    REFILL
}
