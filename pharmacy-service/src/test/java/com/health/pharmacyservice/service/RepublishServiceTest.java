package com.health.pharmacyservice.service;

import com.health.common.events.EventTypes;
import com.health.common.events.PharmacyUpdatedEvent;
import com.health.common.events.Topics;
import com.health.pharmacyservice.dto.response.RepublishResponse;
import com.health.pharmacyservice.entity.Pharmacy;
import com.health.pharmacyservice.entity.PharmacyHours;
import com.health.pharmacyservice.entity.PharmacyStock;
import com.health.pharmacyservice.entity.PharmacyStock.StockStatus;
import com.health.pharmacyservice.outbox.OutboxWriter;
import com.health.pharmacyservice.repository.PharmacyHoursRepository;
import com.health.pharmacyservice.repository.PharmacyRepository;
import com.health.pharmacyservice.repository.PharmacyStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RepublishServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T05:00:00Z");

    private PharmacyRepository pharmacies;
    private PharmacyHoursRepository hours;
    private PharmacyStockRepository stockRepository;
    private StockService stockService;
    private OutboxWriter outbox;
    private RepublishService service;

    private Pharmacy saiKrupa;

    @BeforeEach
    void setUp() {
        pharmacies = mock(PharmacyRepository.class);
        hours = mock(PharmacyHoursRepository.class);
        stockRepository = mock(PharmacyStockRepository.class);
        stockService = mock(StockService.class);
        outbox = mock(OutboxWriter.class);
        service = new RepublishService(pharmacies, hours, stockRepository, stockService, outbox,
                Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));

        saiKrupa = Pharmacy.builder().pharmacyId(UUID.randomUUID()).name("Sai Krupa Medicals").addressLine1("12 Linking Road")
                .addressLine2("Bandra West").city("Mumbai").state("Maharashtra").pinCode("400050").phone("022-26401234")
                .latitude(new BigDecimal("19.059600")).longitude(new BigDecimal("72.829500")).timeZone("Asia/Kolkata")
                .open24Hours(false).active(true).build();
    }

    @Test
    void everyPharmacyAndEveryStockRow_isQueuedAgain() {
        PharmacyStock row = PharmacyStock.builder().pharmacy(saiKrupa).drugKey("paracetamol:650mg:tablet")
                .stockStatus(StockStatus.IN_STOCK).version(3L).build();
        when(pharmacies.findAll()).thenReturn(List.of(saiKrupa));
        when(hours.findByPharmacy_PharmacyIdIn(anyCollection())).thenReturn(List.of(
                PharmacyHours.builder().pharmacy(saiKrupa).dayOfWeek(DayOfWeek.TUESDAY).opensAt(LocalTime.of(9, 0)).closesAt(LocalTime.of(21, 0)).build(),
                PharmacyHours.builder().pharmacy(saiKrupa).dayOfWeek(DayOfWeek.MONDAY).opensAt(LocalTime.of(9, 0)).closesAt(LocalTime.of(21, 0)).build()));
        when(stockRepository.findAll()).thenReturn(List.of(row));

        RepublishResponse result = service.republishAll();

        assertThat(result).isEqualTo(new RepublishResponse(1, 1));
        verify(stockService).publish(row);

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(outbox).add(eq(Topics.PHARMACY_UPDATED), eq(EventTypes.PHARMACY_UPDATED), eq(saiKrupa.getPharmacyId().toString()),
                eq(NOW.toEpochMilli()), payload.capture());
        PharmacyUpdatedEvent event = (PharmacyUpdatedEvent) payload.getValue();
        assertThat(event.name()).isEqualTo("Sai Krupa Medicals");
        assertThat(event.latitude()).isEqualTo(19.0596);
        assertThat(event.timeZone()).isEqualTo("Asia/Kolkata");
        assertThat(event.active()).isTrue();
        // Hours come out in week order, as text.
        assertThat(event.hours()).extracting(PharmacyUpdatedEvent.Hours::day).containsExactly("MONDAY", "TUESDAY");
        assertThat(event.hours().get(0).opensAt()).isEqualTo("09:00");
    }

    @Test
    void anInactivePharmacy_isSentToo_marked_inactive() {
        saiKrupa.setActive(false);
        when(pharmacies.findAll()).thenReturn(List.of(saiKrupa));
        when(hours.findByPharmacy_PharmacyIdIn(anyCollection())).thenReturn(List.of());
        when(stockRepository.findAll()).thenReturn(List.of());

        service.republishAll();

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(outbox, times(1)).add(anyString(), anyString(), anyString(), anyLong(), payload.capture());
        assertThat(((PharmacyUpdatedEvent) payload.getValue()).active()).isFalse();
    }

    @Test
    void nothingToSend_whenThereAreNoPharmacies() {
        when(pharmacies.findAll()).thenReturn(List.of());
        when(stockRepository.findAll()).thenReturn(List.of());

        assertThat(service.republishAll()).isEqualTo(new RepublishResponse(0, 0));
        verify(outbox, times(0)).add(anyString(), anyString(), anyString(), anyLong(), any());
    }
}
