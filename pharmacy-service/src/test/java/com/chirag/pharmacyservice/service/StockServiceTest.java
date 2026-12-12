package com.chirag.pharmacyservice.service;

import com.chirag.common.events.EventTypes;
import com.chirag.common.events.StockUpdatedEvent;
import com.chirag.common.events.Topics;
import com.chirag.common.security.CurrentUser;
import com.chirag.common.security.Role;
import com.chirag.pharmacyservice.client.PrescriptionClient;
import com.chirag.pharmacyservice.dto.request.SetStockRequest;
import com.chirag.pharmacyservice.dto.response.StockResponse;
import com.chirag.pharmacyservice.entity.Pharmacy;
import com.chirag.pharmacyservice.entity.PharmacyStock;
import com.chirag.pharmacyservice.entity.PharmacyStock.StockStatus;
import com.chirag.pharmacyservice.exception.BusinessRuleViolationException;
import com.chirag.pharmacyservice.exception.ConflictException;
import com.chirag.pharmacyservice.exception.PrescriptionServiceUnavailableException;
import com.chirag.pharmacyservice.outbox.OutboxWriter;
import com.chirag.pharmacyservice.repository.PharmacyRepository;
import com.chirag.pharmacyservice.repository.PharmacyStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StockServiceTest {

    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final String KEY = "paracetamol:650mg:tablet";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 27, 10, 0);

    private PharmacyStockRepository stock;
    private PharmacyRepository pharmacies;
    private PrescriptionClient client;
    private OutboxWriter outbox;
    private StockService service;
    private Pharmacy saiKrupa;

    private final CurrentUser meera = new CurrentUser(UUID.randomUUID(), Role.PHARMACY, null, SAI_KRUPA);

    @BeforeEach
    void setUp() {
        stock = mock(PharmacyStockRepository.class);
        pharmacies = mock(PharmacyRepository.class);
        client = mock(PrescriptionClient.class);
        outbox = mock(OutboxWriter.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-27T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
        service = new StockService(stock, pharmacies, client, outbox, clock);

        saiKrupa = Pharmacy.builder().pharmacyId(SAI_KRUPA).name("Sai Krupa").build();
        when(pharmacies.findById(SAI_KRUPA)).thenReturn(Optional.of(saiKrupa));
        when(client.drugKeyExists(KEY)).thenReturn(true);
        // Like the database and Hibernate: a new row starts at version 0, every change adds 1.
        when(stock.saveAndFlush(any(PharmacyStock.class))).thenAnswer(call -> {
            PharmacyStock s = call.getArgument(0);
            s.setVersion(s.getVersion() == null ? 0L : s.getVersion() + 1);
            return s;
        });
    }

    private List<StockUpdatedEvent> events(int expected) {
        ArgumentCaptor<StockUpdatedEvent> payload = ArgumentCaptor.forClass(StockUpdatedEvent.class);
        verify(outbox, times(expected)).add(eq(Topics.STOCK_UPDATED), eq(EventTypes.STOCK_UPDATED),
                eq(SAI_KRUPA + "|" + KEY), anyLong(), payload.capture());
        return payload.getAllValues();
    }

    private PharmacyStock row(StockStatus status, long version) {
        return PharmacyStock.builder().pharmacy(saiKrupa).drugKey(KEY).stockStatus(status)
                .version(version).updatedAt(NOW.minusDays(3)).build();
    }

    @Test
    void theFirstTime_createsTheEntryAtVersionZero() {
        when(stock.findByPharmacy_PharmacyIdAndDrugKey(SAI_KRUPA, KEY)).thenReturn(Optional.empty());

        StockResponse r = service.set(meera, new SetStockRequest(KEY, StockStatus.IN_STOCK, null));

        assertThat(r.stockStatus()).isEqualTo(StockStatus.IN_STOCK);
        assertThat(r.version()).isEqualTo(0L);
        assertThat(r.updatedAt()).isEqualTo(NOW);

        StockUpdatedEvent e = events(1).get(0);
        assertThat(e.pharmacyId()).isEqualTo(SAI_KRUPA);
        assertThat(e.drugKey()).isEqualTo(KEY);
        assertThat(e.stockStatus()).isEqualTo("IN_STOCK");
        assertThat(e.updatedAt()).isEqualTo("2026-11-27T04:30:00Z");
    }

    @Test
    void lowThenOut_eachChangeRaisesTheVersion() {
        PharmacyStock existing = row(StockStatus.IN_STOCK, 0);
        when(stock.findByPharmacy_PharmacyIdAndDrugKey(SAI_KRUPA, KEY)).thenReturn(Optional.of(existing));

        StockResponse low = service.set(meera, new SetStockRequest(KEY, StockStatus.LOW, 0L));
        assertThat(low.version()).isEqualTo(1L);
        assertThat(low.stockStatus()).isEqualTo(StockStatus.LOW);

        StockResponse out = service.set(meera, new SetStockRequest(KEY, StockStatus.OUT, 1L));
        assertThat(out.version()).isEqualTo(2L);
        assertThat(out.updatedAt()).isEqualTo(NOW);

        assertThat(events(2)).extracting(StockUpdatedEvent::stockStatus).containsExactly("LOW", "OUT");
    }

    @Test
    void anOldVersion_isRefused() {
        when(stock.findByPharmacy_PharmacyIdAndDrugKey(SAI_KRUPA, KEY)).thenReturn(Optional.of(row(StockStatus.OUT, 2)));

        assertThatThrownBy(() -> service.set(meera, new SetStockRequest(KEY, StockStatus.IN_STOCK, 0L)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("version is now 2");
        verify(stock, never()).saveAndFlush(any());
    }

    @Test
    void anExistingEntry_needsTheVersion() {
        when(stock.findByPharmacy_PharmacyIdAndDrugKey(SAI_KRUPA, KEY)).thenReturn(Optional.of(row(StockStatus.OUT, 2)));

        assertThatThrownBy(() -> service.set(meera, new SetStockRequest(KEY, StockStatus.IN_STOCK, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("expectedVersion is required");
    }

    @Test
    void aVersionForAnEntryThatDoesNotExist_isRefused() {
        when(stock.findByPharmacy_PharmacyIdAndDrugKey(SAI_KRUPA, KEY)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.set(meera, new SetStockRequest(KEY, StockStatus.IN_STOCK, 5L)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void aDrugKeyThatIsNotInTheCatalogue_isRefused() {
        when(client.drugKeyExists("made-up:1mg:tablet")).thenReturn(false);

        assertThatThrownBy(() -> service.set(meera, new SetStockRequest("made-up:1mg:tablet", StockStatus.IN_STOCK, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("No medication in the catalogue");
        verify(stock, never()).saveAndFlush(any());
    }

    @Test
    void whenPrescriptionServiceIsDown_nothingIsSaved() {
        when(client.drugKeyExists(KEY)).thenThrow(new PrescriptionServiceUnavailableException("down"));

        assertThatThrownBy(() -> service.set(meera, new SetStockRequest(KEY, StockStatus.IN_STOCK, null)))
                .isInstanceOf(PrescriptionServiceUnavailableException.class);
        verify(stock, never()).saveAndFlush(any());
    }

    @Test
    void listShowsOnlyThisPharmacysEntries() {
        when(stock.findByPharmacy_PharmacyIdOrderByDrugKeyAsc(SAI_KRUPA)).thenReturn(List.of(row(StockStatus.LOW, 4)));

        List<StockResponse> rows = service.list(meera);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).version()).isEqualTo(4L);
    }

    @Test
    void onlyAPharmacyMaySeeOrChangeStock() {
        CurrentUser patient = new CurrentUser(UUID.randomUUID(), Role.PATIENT, UUID.randomUUID(), null);
        assertThatThrownBy(() -> service.list(patient)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.set(patient, new SetStockRequest(KEY, StockStatus.IN_STOCK, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    // ------------------------------------------------------------------ bulk

    @Test
    void bulk_setsManyDrugs_eachWithItsOwnVersionRule() {
        String other = "metformin:500mg:tablet";
        when(client.drugKeyExists(other)).thenReturn(true);
        when(stock.findByPharmacy_PharmacyIdAndDrugKey(SAI_KRUPA, KEY)).thenReturn(Optional.empty());
        PharmacyStock existing = PharmacyStock.builder().pharmacy(saiKrupa).drugKey(other).stockStatus(StockStatus.IN_STOCK)
                .version(4L).updatedAt(NOW.minusDays(1)).build();
        when(stock.findByPharmacy_PharmacyIdAndDrugKey(SAI_KRUPA, other)).thenReturn(Optional.of(existing));

        List<StockResponse> r = service.setAll(meera, List.of(
                new SetStockRequest(KEY, StockStatus.LOW, null),
                new SetStockRequest(other, StockStatus.OUT, 4L)));

        assertThat(r).hasSize(2);
        assertThat(r.get(0).version()).isEqualTo(0L);
        assertThat(r.get(1).version()).isEqualTo(5L);
        assertThat(r.get(1).stockStatus()).isEqualTo(StockStatus.OUT);
        verify(outbox, times(2)).add(eq(Topics.STOCK_UPDATED), eq(EventTypes.STOCK_UPDATED), any(), anyLong(), any());
    }

    @Test
    void bulk_oneBadItemStopsTheRequest_theErrorGoesUp_soTheTransactionRollsBack() {
        when(stock.findByPharmacy_PharmacyIdAndDrugKey(SAI_KRUPA, KEY)).thenReturn(Optional.empty());
        when(client.drugKeyExists("made-up:1mg:tablet")).thenReturn(false);

        assertThatThrownBy(() -> service.setAll(meera, List.of(
                new SetStockRequest(KEY, StockStatus.LOW, null),
                new SetStockRequest("made-up:1mg:tablet", StockStatus.LOW, null))))
                .isInstanceOf(BusinessRuleViolationException.class);
    }

    @Test
    void bulk_theSameDrugTwice_isRefusedBeforeAnythingIsSaved() {
        assertThatThrownBy(() -> service.setAll(meera, List.of(
                new SetStockRequest(KEY, StockStatus.LOW, null),
                new SetStockRequest(" " + KEY, StockStatus.OUT, null))))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("appears twice");
        verify(stock, never()).saveAndFlush(any());
    }

    @Test
    void bulk_isForPharmaciesOnly() {
        CurrentUser rohan = new CurrentUser(UUID.randomUUID(), Role.PATIENT, UUID.randomUUID(), null);
        assertThatThrownBy(() -> service.setAll(rohan, List.of(new SetStockRequest(KEY, StockStatus.LOW, null))))
                .isInstanceOf(AccessDeniedException.class);
    }
}
