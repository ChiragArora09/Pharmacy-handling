package com.chirag.notificationservice.service;

import com.chirag.notificationservice.dto.NotificationResponse;
import com.chirag.notificationservice.dto.PageResponse;
import com.chirag.notificationservice.entity.NotificationLog;
import com.chirag.notificationservice.repository.NotificationLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationHistoryServiceTest {

    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");

    private static NotificationLog row(NotificationLog.Status status) {
        return NotificationLog.builder().notificationId(UUID.randomUUID()).patientId(ROHAN).prescriptionId(UUID.randomUUID())
                .templateCode("REFILL_DUE").channel(NotificationLog.Channel.EMAIL).recipient("rohan@example.in")
                .status(status).dedupeKey("k").subject("Time to refill Dolo 650").message("Namaste Rohan")
                .createdAt(LocalDateTime.of(2026, 12, 3, 10, 0)).build();
    }

    @Test
    void aPatientSeesOnlySentMessages_newestFirst() {
        NotificationLogRepository logs = mock(NotificationLogRepository.class);
        when(logs.findByPatientIdAndStatus(eq(ROHAN), eq(NotificationLog.Status.SENT), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(row(NotificationLog.Status.SENT))));
        NotificationHistoryService service = new NotificationHistoryService(logs);

        PageResponse<NotificationResponse> page = service.history(ROHAN, true, 0, 20);

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).subject()).isEqualTo("Time to refill Dolo 650");
        assertThat(page.content().get(0).channel()).isEqualTo("EMAIL");
    }

    @Test
    void anOperatorSeesEveryRow_includingSkippedOnesWithNoChannel() {
        NotificationLogRepository logs = mock(NotificationLogRepository.class);
        NotificationLog skipped = row(NotificationLog.Status.SKIPPED);
        skipped.setChannel(null);
        when(logs.findByPatientId(eq(ROHAN), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(skipped)));

        PageResponse<NotificationResponse> page = new NotificationHistoryService(logs).history(ROHAN, false, 0, 20);

        assertThat(page.content().get(0).channel()).isNull();
        assertThat(page.content().get(0).status()).isEqualTo("SKIPPED");
    }

    @Test
    void theSizeIsKeptBetween1And100() {
        NotificationLogRepository logs = mock(NotificationLogRepository.class);
        when(logs.findByPatientIdAndStatus(any(), any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        NotificationHistoryService service = new NotificationHistoryService(logs);

        service.history(ROHAN, true, -5, 5000);

        var captor = forClass(Pageable.class);
        verify(logs).findByPatientIdAndStatus(any(), any(), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(100);
        assertThat(captor.getValue().getPageNumber()).isEqualTo(0);
    }
}
