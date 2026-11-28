package com.chirag.pharmacyservice.dto.response;

// What the stale-fill job did: how many fills it moved to FAILED, and how many it could not (they are tried again next run).
public record MaintenanceResult(int failed, int skipped) {}
