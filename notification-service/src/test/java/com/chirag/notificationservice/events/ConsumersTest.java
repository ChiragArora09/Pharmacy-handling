package com.chirag.notificationservice.events;

import com.chirag.common.events.EventCodec;
import com.chirag.common.events.EventEnvelope;
import com.chirag.common.events.FillStatusChangedEvent;
import com.chirag.common.events.NonRetryableEventException;
import com.chirag.common.events.RefillDueEvent;
import com.chirag.notificationservice.dto.ReminderRequest;
import com.chirag.notificationservice.dto.ReminderResult;
import com.chirag.notificationservice.exception.PatientServiceUnavailableException;
import com.chirag.notificationservice.exception.ResourceNotFoundException;
import com.chirag.notificationservice.service.FillMessageService;
import com.chirag.notificationservice.service.FillMessageService.Outcome;
import com.chirag.notificationservice.service.ReminderService;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ConsumersTest {

    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID RX = UUID.fromString("30000000-0000-4000-8000-000000000001");
    private static final UUID FILL = UUID.fromString("50000000-0000-4000-8000-000000000001");

    private final EventCodec codec = new EventCodec();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-03T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
    private final ReminderService reminders = mock(ReminderService.class);
    private final FillMessageService messages = mock(FillMessageService.class);
    private final RefillDueConsumer dueConsumer = new RefillDueConsumer(reminders, codec);
    private final FillStatusConsumer fillConsumer = new FillStatusConsumer(messages, codec);

    private String due(String reason, String dueDate, String scanDate) {
        return codec.toJson(EventEnvelope.of("refill.due", 0, new RefillDueEvent(RX, ROHAN, UUID.randomUUID(), "Sai Krupa",
                "022-26401234", "Dolo 650", reason, dueDate, 2, scanDate), clock));
    }

    private String fill(String to) {
        return codec.toJson(EventEnvelope.of("fill.status-changed", 1, new FillStatusChangedEvent(FILL, RX, ROHAN, UUID.randomUUID(),
                "Sai Krupa", "022-26401234", "Dolo 650", "IN_PROGRESS", to, null, "2026-12-03T04:30:00Z"), clock));
    }

    @Test
    void aRefillDueEvent_becomesAReminderRequest() {
        when(reminders.remind(any())).thenReturn(new ReminderResult("LEAD", false, 1, 0, 0, 0));

        ReminderResult result = dueConsumer.handle(due("REFILL_DUE", "2026-12-06", "2026-12-03"));

        assertThat(result.sent()).isEqualTo(1);
        ArgumentCaptor<ReminderRequest> request = ArgumentCaptor.forClass(ReminderRequest.class);
        verify(reminders).remind(request.capture());
        assertThat(request.getValue().patientId()).isEqualTo(ROHAN);
        assertThat(request.getValue().prescriptionId()).isEqualTo(RX);
        assertThat(request.getValue().dueDate()).isEqualTo(LocalDate.of(2026, 12, 6));
        assertThat(request.getValue().scanDate()).isEqualTo(LocalDate.of(2026, 12, 3));
        assertThat(request.getValue().medicationName()).isEqualTo("Dolo 650");
        assertThat(request.getValue().reason().name()).isEqualTo("REFILL_DUE");
    }

    @Test
    void aRefillDueEvent_thatIsBroken_isNotRetried() {
        for (String bad : new String[]{"not json", "", "{\"eventId\":null}",
                due("SOMETHING_ELSE", "2026-12-06", null), due("REFILL_DUE", "soon", null)}) {
            assertThatThrownBy(() -> dueConsumer.handle(bad)).isInstanceOf(NonRetryableEventException.class);
        }
        verifyNoMoreInteractions(reminders);
    }

    @Test
    void anUnknownPatient_isNotRetried_butPatientServiceDownIs() {
        doThrow(new ResourceNotFoundException("Patient not found")).when(reminders).remind(any());
        assertThatThrownBy(() -> dueConsumer.handle(due("REFILL_DUE", "2026-12-06", null)))
                .isInstanceOf(NonRetryableEventException.class).hasMessageContaining("Patient not found");

        doThrow(new PatientServiceUnavailableException("down")).when(reminders).remind(any());
        assertThatThrownBy(() -> dueConsumer.handle(due("REFILL_DUE", "2026-12-06", null)))
                .isInstanceOf(PatientServiceUnavailableException.class);
    }

    @Test
    void aFillEvent_goesToTheMessageService() {
        when(messages.onFillChanged(any())).thenReturn(Outcome.SENT);

        assertThat(fillConsumer.handle(fill("READY_FOR_PICKUP"))).isEqualTo(Outcome.SENT);

        ArgumentCaptor<FillStatusChangedEvent> event = ArgumentCaptor.forClass(FillStatusChangedEvent.class);
        verify(messages).onFillChanged(event.capture());
        assertThat(event.getValue().toStatus()).isEqualTo("READY_FOR_PICKUP");
        assertThat(event.getValue().fillId()).isEqualTo(FILL);
    }

    @Test
    void aBrokenFillEvent_isNotRetried() {
        assertThatThrownBy(() -> fillConsumer.handle("{oops")).isInstanceOf(NonRetryableEventException.class);
        String noPatient = codec.toJson(EventEnvelope.of("fill.status-changed", 1, new FillStatusChangedEvent(FILL, RX, null, null,
                null, null, "Dolo", null, "FAILED", null, null), clock));
        assertThatThrownBy(() -> fillConsumer.handle(noPatient)).isInstanceOf(NonRetryableEventException.class);
        verifyNoMoreInteractions(messages);
    }

    @Test
    void aFillEventForAnUnknownPatient_isNotRetried() {
        doThrow(new ResourceNotFoundException("Patient not found")).when(messages).onFillChanged(any());
        assertThatThrownBy(() -> fillConsumer.handle(fill("FAILED"))).isInstanceOf(NonRetryableEventException.class);
    }
}
