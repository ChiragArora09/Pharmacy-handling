package com.health.availabilityservice.search;

import com.health.common.events.PharmacyUpdatedEvent;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OpeningHoursTest {

    private static PharmacyUpdatedEvent pharmacy(String zone, boolean h24, List<PharmacyUpdatedEvent.Hours> hours) {
        return new PharmacyUpdatedEvent(UUID.randomUUID(), "P", "a", "b", "c", "d", "400001", "1", 19.0, 72.0, zone, h24, true, hours);
    }

    private static Clock at(String utc) {
        return Clock.fixed(Instant.parse(utc), ZoneId.of("UTC"));
    }

    private static final List<PharmacyUpdatedEvent.Hours> FRIDAY = List.of(new PharmacyUpdatedEvent.Hours("FRIDAY", "09:00", "21:00"));

    @Test
    void opensOnTheMinuteAndClosesOnTheMinute() {
        // 03:30 UTC is 09:00 in India on Friday 2026-12-04.
        assertThat(OpeningHours.today(pharmacy("Asia/Kolkata", false, FRIDAY), at("2026-12-04T03:30:00Z")).openNow()).isTrue();
        assertThat(OpeningHours.today(pharmacy("Asia/Kolkata", false, FRIDAY), at("2026-12-04T03:29:00Z")).openNow()).isFalse();
        // 15:30 UTC is 21:00 in India: closed (the closing minute is not open).
        assertThat(OpeningHours.today(pharmacy("Asia/Kolkata", false, FRIDAY), at("2026-12-04T15:30:00Z")).openNow()).isFalse();
        assertThat(OpeningHours.today(pharmacy("Asia/Kolkata", false, FRIDAY), at("2026-12-04T15:29:00Z")).openNow()).isTrue();
    }

    @Test
    void aDayWithoutHours_isClosed() {
        // Saturday in India.
        OpeningHours.Today today = OpeningHours.today(pharmacy("Asia/Kolkata", false, FRIDAY), at("2026-12-05T05:00:00Z"));

        assertThat(today.openNow()).isFalse();
        assertThat(today.text()).isEqualTo("Closed today");
    }

    @Test
    void theDayIsTheDayInThePharmacysZone() {
        // 19:00 UTC on Friday is 00:30 on Saturday in India: Friday's hours do not apply.
        assertThat(OpeningHours.today(pharmacy("Asia/Kolkata", false, FRIDAY), at("2026-12-04T19:00:00Z")).text()).isEqualTo("Closed today");
    }

    @Test
    void anUnknownTimeZone_neverBreaksTheSearch() {
        OpeningHours.Today today = OpeningHours.today(pharmacy("Mars/Olympus", false, FRIDAY), at("2026-12-04T05:00:00Z"));

        assertThat(today.openNow()).isFalse();
        assertThat(today.text()).isEqualTo("Hours not known");
    }

    @Test
    void hoursWithSecondsAreAccepted() {
        List<PharmacyUpdatedEvent.Hours> withSeconds = List.of(new PharmacyUpdatedEvent.Hours("FRIDAY", "09:00:00", "21:30:00"));

        assertThat(OpeningHours.today(pharmacy("Asia/Kolkata", false, withSeconds), at("2026-12-04T05:00:00Z")).text()).isEqualTo("09:00 - 21:30");
    }
}
