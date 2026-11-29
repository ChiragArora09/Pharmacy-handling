package com.chirag.pharmacyservice.dto.response;

import java.time.LocalDate;
import java.util.List;

// A pharmacy's numbers for a range of days. Fills are counted on the day they were REQUESTED, and the status
// is the one they have now (so "pickedUp" for a day means: of the fills requested that day, how many were picked up).
public record FillStatsResponse(
        LocalDate from,
        LocalDate to,
        long requested,
        long pickedUp,
        long failed,
        long cancelled,
        // Average hours from the request until the fill was READY_FOR_PICKUP / PICKED_UP. Null when no fill got there.
        Double averageHoursToReady,
        Double averageHoursToPickup,
        // One row for every day in the range, also days with no fills (all zeros).
        List<Day> days
) {
    public record Day(LocalDate date, long requested, long pickedUp, long failed, long cancelled) {}
}
