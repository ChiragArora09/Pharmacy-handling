package com.health.prescriptionservice.service;

import com.health.common.events.FillStatusChangedEvent;
import com.health.prescriptionservice.dto.request.RecordFillRequest;
import com.health.prescriptionservice.entity.ProcessedEvent;
import com.health.prescriptionservice.exception.BusinessRuleViolationException;
import com.health.prescriptionservice.exception.ResourceNotFoundException;
import com.health.prescriptionservice.repository.ProcessedEventRepository;
import com.health.prescriptionservice.service.FillEventService.Outcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class FillEventServiceTest {

    private static final UUID RX = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final UUID FILL = UUID.fromString("50000000-0000-4000-8000-000000000001");
    private static final UUID EVENT = UUID.fromString("e0000000-0000-4000-8000-000000000001");

    private PrescriptionService prescriptions;
    private ProcessedEventRepository processed;
    private FillEventService service;

    @BeforeEach
    void setUp() {
        prescriptions = mock(PrescriptionService.class);
        processed = mock(ProcessedEventRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-03T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
        service = new FillEventService(prescriptions, processed, clock);
    }

    private static FillStatusChangedEvent event(String to, String changedAt) {
        return new FillStatusChangedEvent(FILL, RX, UUID.randomUUID(), UUID.randomUUID(), "Sai Krupa", "022-26401234",
                "Dolo 650", null, to, null, changedAt);
    }

    @Test
    void pending_pausesReminders_andRemembersTheEvent() {
        assertThat(service.apply(EVENT, event("PENDING", "2026-12-03T04:30:00Z"))).isEqualTo(Outcome.APPLIED);

        verify(prescriptions).pauseReminders(RX);
        ArgumentCaptor<ProcessedEvent> saved = ArgumentCaptor.forClass(ProcessedEvent.class);
        verify(processed).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEventId()).isEqualTo(EVENT);
    }

    @Test
    void failedAndCancelled_resumeReminders() {
        service.apply(EVENT, event("FAILED", null));
        service.apply(UUID.randomUUID(), event("CANCELLED", null));

        verify(prescriptions, org.mockito.Mockito.times(2)).resumeReminders(RX);
    }

    @Test
    void pickedUp_recordsTheFill_onTheIndianDayOfPickup() {
        // 20:00 UTC on 2 Dec is 01:30 on 3 Dec in India.
        service.apply(EVENT, event("PICKED_UP", "2026-12-02T20:00:00Z"));

        ArgumentCaptor<RecordFillRequest> request = ArgumentCaptor.forClass(RecordFillRequest.class);
        verify(prescriptions).recordFill(org.mockito.ArgumentMatchers.eq(RX), request.capture());
        assertThat(request.getValue().filledDate()).isEqualTo(LocalDate.of(2026, 12, 3));
    }

    @Test
    void pickedUpWithNoTime_usesToday() {
        service.apply(EVENT, event("PICKED_UP", null));

        ArgumentCaptor<RecordFillRequest> request = ArgumentCaptor.forClass(RecordFillRequest.class);
        verify(prescriptions).recordFill(org.mockito.ArgumentMatchers.eq(RX), request.capture());
        assertThat(request.getValue().filledDate()).isEqualTo(LocalDate.of(2026, 12, 3));
    }

    @Test
    void aRepeatedEvent_changesNothing() {
        when(processed.existsById(EVENT)).thenReturn(true);

        assertThat(service.apply(EVENT, event("PICKED_UP", "2026-12-03T04:30:00Z"))).isEqualTo(Outcome.DUPLICATE);

        verifyNoMoreInteractions(prescriptions);
        verify(processed, never()).saveAndFlush(any());
    }

    @Test
    void otherStatuses_areIgnored_andNotRemembered() {
        for (String status : new String[]{"IN_PROGRESS", "READY_FOR_PICKUP", "OUT_OF_STOCK"}) {
            assertThat(service.apply(EVENT, event(status, null))).isEqualTo(Outcome.IGNORED);
        }
        verifyNoMoreInteractions(prescriptions);
        verify(processed, never()).saveAndFlush(any());
    }

    @Test
    void ifTheChangeIsRefused_theEventIsNotRemembered_andTheErrorGoesUp() {
        doThrow(new BusinessRuleViolationException("No refills remaining")).when(prescriptions).recordFill(any(), any());

        assertThatThrownBy(() -> service.apply(EVENT, event("PICKED_UP", null))).isInstanceOf(BusinessRuleViolationException.class);
        verify(processed, never()).saveAndFlush(any());
    }

    @Test
    void anUnknownPrescription_isNotFound() {
        doThrow(new ResourceNotFoundException("Prescription not found")).when(prescriptions).pauseReminders(any());
        assertThatThrownBy(() -> service.apply(EVENT, event("PENDING", null))).isInstanceOf(ResourceNotFoundException.class);
    }
}
