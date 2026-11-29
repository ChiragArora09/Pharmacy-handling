package com.chirag.pharmacyservice.dto.response;

// How many fills a pharmacy has in each status. "open" is the four statuses where the patient is still waiting.
public record FillSummaryResponse(
        long pending,
        long inProgress,
        long readyForPickup,
        long outOfStock,
        long pickedUp,
        long failed,
        long cancelled,
        long open
) {}
