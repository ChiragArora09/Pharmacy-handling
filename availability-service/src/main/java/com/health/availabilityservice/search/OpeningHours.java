package com.health.availabilityservice.search;

import com.health.common.events.PharmacyUpdatedEvent;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;

// "Open now" and "today's hours", worked out in the PHARMACY's own time zone. A traveler in another time zone still
// gets the right answer, because the pharmacy's clock is the one that counts.
final class OpeningHours {

    record Today(boolean openNow, String text) {
    }

    private OpeningHours() {
    }

    static Today today(PharmacyUpdatedEvent pharmacy, Clock clock) {
        if (pharmacy.open24Hours()) {
            return new Today(true, "Open 24 hours");
        }
        ZonedDateTime now;
        try {
            now = ZonedDateTime.now(clock.withZone(ZoneId.of(pharmacy.timeZone())));
        } catch (DateTimeException e) {
            return new Today(false, "Hours not known");
        }
        String today = now.getDayOfWeek().name();
        LocalTime time = now.toLocalTime();
        if (pharmacy.hours() == null) {
            return new Today(false, "Closed today");
        }
        for (PharmacyUpdatedEvent.Hours h : pharmacy.hours()) {
            if (!today.equals(h.day())) {
                continue;
            }
            try {
                LocalTime opens = LocalTime.parse(h.opensAt());
                LocalTime closes = LocalTime.parse(h.closesAt());
                boolean open = !time.isBefore(opens) && time.isBefore(closes);
                return new Today(open, short5(opens) + " - " + short5(closes));
            } catch (DateTimeParseException e) {
                return new Today(false, "Hours not known");
            }
        }
        return new Today(false, "Closed today");
    }

    private static String short5(LocalTime time) {
        return time.toString().substring(0, 5);
    }
}
