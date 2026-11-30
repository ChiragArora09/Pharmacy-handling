package com.chirag.pharmacyservice.controller;

import com.chirag.common.security.CommonSecurityAutoConfiguration;
import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.Role;
import com.chirag.pharmacyservice.dto.response.FillResponse;
import com.chirag.pharmacyservice.dto.response.FillStatsResponse;
import com.chirag.pharmacyservice.dto.response.FillSummaryResponse;
import com.chirag.pharmacyservice.dto.response.MaintenanceResult;
import com.chirag.pharmacyservice.dto.response.StockResponse;
import com.chirag.pharmacyservice.entity.FillRecord.FillStatus;
import com.chirag.pharmacyservice.entity.PharmacyStock.StockStatus;
import com.chirag.pharmacyservice.exception.BusinessRuleViolationException;
import com.chirag.pharmacyservice.exception.ConflictException;
import com.chirag.pharmacyservice.exception.PrescriptionServiceUnavailableException;
import com.chirag.pharmacyservice.job.StaleFillJob;
import com.chirag.pharmacyservice.service.AvailabilityService;
import com.chirag.pharmacyservice.service.FillService;
import com.chirag.pharmacyservice.service.PharmacyService;
import com.chirag.pharmacyservice.service.StockService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Who may call what, with real tokens and the real security filter chain. The services are mocks:
// whose-data checks are tested in FillServiceTest and FillAccessTest, so here a service that "refuses"
// just throws what the real one would throw.
@WebMvcTest({FillController.class, StockController.class, PharmacyController.class, AvailabilityController.class})
@Import(CommonSecurityAutoConfiguration.class)
@TestPropertySource(properties = "app.security.jwt.secret=" + TestTokens.SECRET)
class PharmacyControllerSecurityTest {

    private static final UUID RX = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final UUID FILL = UUID.fromString("c0000000-0000-4000-8000-000000000001");
    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");

    private static final String REQUEST = "{\"prescriptionId\":\"" + RX + "\"}";
    private static final String MOVE = "{\"toStatus\":\"IN_PROGRESS\",\"expectedVersion\":0}";
    private static final String STOCK = "{\"drugKey\":\"paracetamol:650mg:tablet\",\"stockStatus\":\"LOW\",\"expectedVersion\":0}";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtIssuer issuer;
    @MockBean
    private FillService fillService;
    @MockBean
    private StaleFillJob staleFillJob;
    @MockBean
    private StockService stockService;
    @MockBean
    private PharmacyService pharmacyService;
    @MockBean
    private AvailabilityService availabilityService;

    private String patient() {
        return TestTokens.bearer(issuer, Role.PATIENT, ROHAN, null);
    }

    private String pharmacy() {
        return TestTokens.bearer(issuer, Role.PHARMACY, null, SAI_KRUPA);
    }

    private String admin() {
        return TestTokens.bearer(issuer, Role.ADMIN, null, null);
    }

    private String service() {
        return TestTokens.bearer(issuer, Role.SERVICE, null, null);
    }

    private FillResponse sampleFill(FillStatus status) {
        return new FillResponse(FILL, RX, ROHAN, SAI_KRUPA, "Sai Krupa Chemists & Druggists", "+91 22 2410 5566",
                "Dolo 650", status, LocalDateTime.of(2026, 11, 27, 10, 0), null, null, null, 0L);
    }

    // ------------------------------------------------------------------ no token, bad tokens

    @Test
    void noToken_is401() throws Exception {
        mockMvc.perform(get("/api/v1/fills")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/stock")).andExpect(status().isUnauthorized());
    }

    @Test
    void anExpiredToken_andAForgedToken_are401() throws Exception {
        mockMvc.perform(get("/api/v1/fills").header("Authorization", TestTokens.bearerThatHasExpired())).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/fills").header("Authorization", TestTokens.bearerFromAnotherSecret())).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ requesting a refill

    @Test
    void refillRequest_isForPatientsOnly() throws Exception {
        for (String token : new String[]{pharmacy(), admin(), service()}) {
            mockMvc.perform(post("/api/v1/fills/refill-requests").header("Authorization", token).header("Idempotency-Key", "k1")
                    .contentType(MediaType.APPLICATION_JSON).content(REQUEST)).andExpect(status().isForbidden());
        }
        verify(fillService, never()).requestRefill(any(), any(), any());
    }

    @Test
    void refillRequest_aNewOneIs201_theSameKeyAgainIs200() throws Exception {
        when(fillService.requestRefill(any(), eq(RX), eq("k-new"))).thenReturn(new FillService.RefillResult(sampleFill(FillStatus.PENDING), true));
        when(fillService.requestRefill(any(), eq(RX), eq("k-again"))).thenReturn(new FillService.RefillResult(sampleFill(FillStatus.PENDING), false));

        mockMvc.perform(post("/api/v1/fills/refill-requests").header("Authorization", patient()).header("Idempotency-Key", "k-new")
                .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.fillStatus").value("PENDING"));
        mockMvc.perform(post("/api/v1/fills/refill-requests").header("Authorization", patient()).header("Idempotency-Key", "k-again")
                .contentType(MediaType.APPLICATION_JSON).content(REQUEST)).andExpect(status().isOk());
    }

    @Test
    void refillRequest_withoutTheKeyHeader_is400() throws Exception {
        mockMvc.perform(post("/api/v1/fills/refill-requests").header("Authorization", patient())
                .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Missing required header: Idempotency-Key"));
    }

    @Test
    void refillRequest_whenPrescriptionServiceIsDown_is503WithRetryAfter() throws Exception {
        when(fillService.requestRefill(any(), any(), any())).thenThrow(new PrescriptionServiceUnavailableException("down"));

        mockMvc.perform(post("/api/v1/fills/refill-requests").header("Authorization", patient()).header("Idempotency-Key", "k2")
                .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "30"));
    }

    @Test
    void refillRequest_whenNotEligible_is409() throws Exception {
        when(fillService.requestRefill(any(), any(), any())).thenThrow(new ConflictException("A refill is already requested for this prescription."));

        mockMvc.perform(post("/api/v1/fills/refill-requests").header("Authorization", patient()).header("Idempotency-Key", "k3")
                .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("A refill is already requested for this prescription."));
    }

    // ------------------------------------------------------------------ original fill, lists, reads

    @Test
    void startOriginal_isForPharmaciesOnly() throws Exception {
        when(fillService.startOriginal(any(), eq(RX))).thenReturn(sampleFill(FillStatus.PENDING));

        mockMvc.perform(post("/api/v1/fills/start-original").header("Authorization", patient())
                .contentType(MediaType.APPLICATION_JSON).content(REQUEST)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/fills/start-original").header("Authorization", pharmacy())
                .contentType(MediaType.APPLICATION_JSON).content(REQUEST)).andExpect(status().isCreated());
    }

    @Test
    void listFills_isForPatientsAndPharmacies() throws Exception {
        when(fillService.list(any(), any())).thenReturn(List.of(sampleFill(FillStatus.PENDING)));

        mockMvc.perform(get("/api/v1/fills").header("Authorization", patient())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/fills").header("Authorization", pharmacy()).param("status", "PENDING")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/fills").header("Authorization", admin())).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/fills").header("Authorization", service())).andExpect(status().isForbidden());
    }

    @Test
    void getOneFill_adminIsRefused_andSomeoneElsesFillIs403() throws Exception {
        when(fillService.get(any(), eq(FILL))).thenReturn(sampleFill(FillStatus.PENDING));

        mockMvc.perform(get("/api/v1/fills/" + FILL).header("Authorization", patient())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/fills/" + FILL).header("Authorization", admin())).andExpect(status().isForbidden());

        when(fillService.get(any(), eq(FILL))).thenThrow(new AccessDeniedException("not yours"));
        mockMvc.perform(get("/api/v1/fills/" + FILL).header("Authorization", pharmacy())).andExpect(status().isForbidden());
    }

    @Test
    void history_isForPatientsPharmaciesAndServices() throws Exception {
        when(fillService.history(any(), eq(FILL))).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/fills/" + FILL + "/history").header("Authorization", patient())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/fills/" + FILL + "/history").header("Authorization", service())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/fills/" + FILL + "/history").header("Authorization", admin())).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ status moves

    @Test
    void statusMove_isForPharmaciesOnly() throws Exception {
        when(fillService.changeStatus(any(), eq(FILL), any())).thenReturn(sampleFill(FillStatus.IN_PROGRESS));

        mockMvc.perform(post("/api/v1/fills/" + FILL + "/status").header("Authorization", patient())
                .contentType(MediaType.APPLICATION_JSON).content(MOVE)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/fills/" + FILL + "/status").header("Authorization", pharmacy())
                .contentType(MediaType.APPLICATION_JSON).content(MOVE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fillStatus").value("IN_PROGRESS"));
    }

    @Test
    void statusMove_needsTheVersion_andAValidStatus() throws Exception {
        mockMvc.perform(post("/api/v1/fills/" + FILL + "/status").header("Authorization", pharmacy())
                .contentType(MediaType.APPLICATION_JSON).content("{\"toStatus\":\"IN_PROGRESS\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/fills/" + FILL + "/status").header("Authorization", pharmacy())
                .contentType(MediaType.APPLICATION_JSON).content("{\"toStatus\":\"SHIPPED\",\"expectedVersion\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void statusMove_illegalIs400_staleIs409() throws Exception {
        when(fillService.changeStatus(any(), eq(FILL), any()))
                .thenThrow(new BusinessRuleViolationException("A fill cannot move from PENDING to PICKED_UP."))
                .thenThrow(new ConflictException("This fill was changed by someone else."));

        mockMvc.perform(post("/api/v1/fills/" + FILL + "/status").header("Authorization", pharmacy())
                .contentType(MediaType.APPLICATION_JSON).content(MOVE)).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/fills/" + FILL + "/status").header("Authorization", pharmacy())
                .contentType(MediaType.APPLICATION_JSON).content(MOVE)).andExpect(status().isConflict());
    }

    // ------------------------------------------------------------------ the operator

    @Test
    void failStale_isForAdminOnly() throws Exception {
        when(staleFillJob.run()).thenReturn(new MaintenanceResult(2, 0));

        mockMvc.perform(post("/api/v1/fills/maintenance/fail-stale").header("Authorization", pharmacy())).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/fills/maintenance/fail-stale").header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.failed").value(2));
    }

    // ------------------------------------------------------------------ stock

    @Test
    void stock_isForPharmaciesOnly() throws Exception {
        when(stockService.list(any())).thenReturn(List.of());
        when(stockService.set(any(), any())).thenReturn(
                new StockResponse("paracetamol:650mg:tablet", StockStatus.LOW, 1L, LocalDateTime.of(2026, 11, 27, 10, 0)));

        mockMvc.perform(get("/api/v1/stock").header("Authorization", pharmacy())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/stock").header("Authorization", patient())).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/stock").header("Authorization", patient())
                .contentType(MediaType.APPLICATION_JSON).content(STOCK)).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/stock").header("Authorization", pharmacy())
                .contentType(MediaType.APPLICATION_JSON).content(STOCK))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void stock_needsADrugKeyAndAStatus() throws Exception {
        mockMvc.perform(put("/api/v1/stock").header("Authorization", pharmacy())
                .contentType(MediaType.APPLICATION_JSON).content("{\"stockStatus\":\"LOW\"}")).andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/stock").header("Authorization", pharmacy())
                .contentType(MediaType.APPLICATION_JSON).content("{\"drugKey\":\"x:1mg:tablet\",\"stockStatus\":\"PLENTY\"}")).andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ cancel, summary, bulk stock, directory

    @Test
    void cancel_isForPatientsOnly() throws Exception {
        for (String token : new String[]{pharmacy(), admin(), service()}) {
            mockMvc.perform(post("/api/v1/fills/" + FILL + "/cancel").header("Authorization", token)).andExpect(status().isForbidden());
        }
        verify(fillService, never()).cancel(any(), any());
    }

    @Test
    void cancel_aPatientGets200() throws Exception {
        when(fillService.cancel(any(), eq(FILL))).thenReturn(sampleFill(FillStatus.CANCELLED));

        mockMvc.perform(post("/api/v1/fills/" + FILL + "/cancel").header("Authorization", patient()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fillStatus").value("CANCELLED"));
    }

    @Test
    void summary_isForPharmaciesOnly() throws Exception {
        when(fillService.summary(any())).thenReturn(new FillSummaryResponse(1, 2, 3, 4, 5, 6, 7, 10));

        mockMvc.perform(get("/api/v1/fills/summary").header("Authorization", pharmacy()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.open").value(10));
        mockMvc.perform(get("/api/v1/fills/summary").header("Authorization", patient())).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/fills/summary")).andExpect(status().isUnauthorized());
    }

    @Test
    void stats_isForPharmaciesOnly_andABadDateIs400() throws Exception {
        when(fillService.stats(any(), any(), any())).thenReturn(new FillStatsResponse(
                LocalDate.of(2026, 11, 21), LocalDate.of(2026, 11, 27), 4, 1, 1, 1, 3.0, 6.0, List.of()));

        mockMvc.perform(get("/api/v1/fills/stats").header("Authorization", pharmacy()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.requested").value(4));
        mockMvc.perform(get("/api/v1/fills/stats?from=2026-11-01&to=2026-11-07").header("Authorization", pharmacy()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/fills/stats?from=yesterday").header("Authorization", pharmacy()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/fills/stats").header("Authorization", patient())).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/fills/stats")).andExpect(status().isUnauthorized());
    }

    @Test
    void listByPrescription_passesTheFilterOn() throws Exception {
        mockMvc.perform(get("/api/v1/fills?prescriptionId=b0000000-0000-4000-8000-000000000001")
                        .header("Authorization", patient()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/fills?prescriptionId=not-a-uuid").header("Authorization", patient()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void bulkStock_isForPharmaciesOnly_andAnEmptyListIs400() throws Exception {
        String body = "{\"items\":[" + STOCK + "]}";
        mockMvc.perform(put("/api/v1/stock/bulk").header("Authorization", patient())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/stock/bulk").header("Authorization", pharmacy())
                .contentType(MediaType.APPLICATION_JSON).content("{\"items\":[]}")).andExpect(status().isBadRequest());
    }

    @Test
    void theDirectory_needsALogin_butAnyRoleMayLook() throws Exception {
        when(pharmacyService.list(any(), any())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/pharmacies")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/pharmacies").header("Authorization", patient())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/pharmacies").header("Authorization", pharmacy())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/pharmacies/nearby").param("latitude", "19.05").param("longitude", "72.83")
                .header("Authorization", patient())).andExpect(status().isOk());
    }

    @Test
    void medicineSearch_needsALogin_butAnyRoleMayAsk() throws Exception {
        when(availabilityService.search(any(), anyDouble(), anyDouble(), anyDouble())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/availability").param("drugKey", "paracetamol:650mg:tablet")
                .param("latitude", "19.05").param("longitude", "72.83")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/availability").param("drugKey", "paracetamol:650mg:tablet")
                .param("latitude", "19.05").param("longitude", "72.83").header("Authorization", patient())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/availability").param("drugKey", "paracetamol:650mg:tablet")
                .param("latitude", "19.05").param("longitude", "72.83").header("Authorization", pharmacy())).andExpect(status().isOk());
        // drugKey, latitude and longitude are all required
        mockMvc.perform(get("/api/v1/availability").param("latitude", "19.05").param("longitude", "72.83")
                .header("Authorization", patient())).andExpect(status().isBadRequest());
    }
}
