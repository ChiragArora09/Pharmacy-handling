package com.chirag.prescriptionservice.controller;

import com.chirag.common.security.CommonSecurityAutoConfiguration;
import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.Role;
import com.chirag.prescriptionservice.dto.request.CreateMedicationRequest;
import com.chirag.prescriptionservice.dto.request.CreatePrescriberRequest;
import com.chirag.prescriptionservice.dto.request.CreatePrescriptionRequest;
import com.chirag.prescriptionservice.dto.response.EligibilityReason;
import com.chirag.prescriptionservice.dto.response.FillType;
import com.chirag.prescriptionservice.dto.response.HousekeepingResult;
import com.chirag.prescriptionservice.dto.response.MedicationResponse;
import com.chirag.prescriptionservice.dto.response.PageResponse;
import com.chirag.prescriptionservice.dto.response.PrescriberResponse;
import com.chirag.prescriptionservice.dto.response.PrescriptionResponse;
import com.chirag.prescriptionservice.dto.response.RefillEligibilityResponse;
import com.chirag.prescriptionservice.entity.Prescription;
import com.chirag.prescriptionservice.exception.ResourceNotFoundException;
import com.chirag.prescriptionservice.service.MedicationService;
import com.chirag.prescriptionservice.service.PrescriberService;
import com.chirag.prescriptionservice.service.PrescriptionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Who may do what, with real tokens and the real security filter chain. The services are mocks.
// The prescription in these tests belongs to ROHAN and is held at SAI_KRUPA (pharmacy 01).
@WebMvcTest({PrescriptionController.class, MedicationController.class, PrescriberController.class})
@Import(CommonSecurityAutoConfiguration.class)
@TestPropertySource(properties = "app.security.jwt.secret=" + TestTokens.SECRET)
class PrescriptionControllerSecurityTest {

    private static final UUID RX_ID = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PRIYA = UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID NAMMA = UUID.fromString("10000000-0000-4000-8000-000000000007");

    private static final String CREATE_BODY = """
            {
              "patientId": "20000000-0000-4000-8000-000000000001",
              "medicationId": 14,
              "prescriberId": 1,
              "rxNumber": "RX-2026-0100",
              "quantityPrescribed": 30,
              "daysSupply": 30,
              "refillsAuthorized": 3,
              "writtenDate": "2026-11-20"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtIssuer jwtIssuer;

    @MockBean
    private PrescriptionService prescriptionService;

    @MockBean
    private MedicationService medicationService;

    @MockBean
    private PrescriberService prescriberService;

    private String patient(UUID patientId) {
        return TestTokens.bearer(jwtIssuer, Role.PATIENT, patientId, null);
    }

    private String pharmacy(UUID pharmacyId) {
        return TestTokens.bearer(jwtIssuer, Role.PHARMACY, null, pharmacyId);
    }

    private String admin() {
        return TestTokens.bearer(jwtIssuer, Role.ADMIN, null, null);
    }

    private String service() {
        return TestTokens.bearer(jwtIssuer, Role.SERVICE, null, null);
    }

    private static MedicationResponse dolo() {
        return new MedicationResponse(14L, "IN-MED-0014", "Dolo 650", "paracetamol", "650 mg", "tablet",
                false, "paracetamol:650mg:tablet");
    }

    private static PrescriptionResponse prescription() {
        PrescriberResponse doctor = new PrescriberResponse(1L, "MMC/2009/10101", "Anil", "Deshpande", null);
        return new PrescriptionResponse(RX_ID, ROHAN, SAI_KRUPA, dolo(), doctor, "RX-2026-0100",
                new BigDecimal("30"), 30, 3, 3, null, null, null,
                Prescription.Status.ACTIVE, LocalDate.of(2026, 11, 20), null);
    }

    private void theStoredPrescriptionExists() {
        when(prescriptionService.getById(RX_ID)).thenReturn(prescription());
    }

    // ------------------------------------------------------------------ no token, bad token

    @Test
    void everyCallNeedsAToken() throws Exception {
        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/medications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/prescribers")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/prescriptions").contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/v1/prescriptions"));
    }

    @Test
    void aTokenFromAnotherSecret_isRefused() throws Exception {
        mockMvc.perform(get("/api/v1/medications").header("Authorization", TestTokens.bearerFromAnotherSecret()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anExpiredToken_isRefused() throws Exception {
        mockMvc.perform(get("/api/v1/medications").header("Authorization", TestTokens.bearerThatHasExpired()))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ create: pharmacy login only

    @Test
    void create_withAPharmacyToken_answers201_andUsesThePharmacyFromTheToken() throws Exception {
        when(prescriptionService.create(any(CreatePrescriptionRequest.class), eq(SAI_KRUPA))).thenReturn(prescription());

        mockMvc.perform(post("/api/v1/prescriptions").header("Authorization", pharmacy(SAI_KRUPA))
                        .contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rxNumber").value("RX-2026-0100"))
                .andExpect(jsonPath("$.pharmacyId").value(SAI_KRUPA.toString()));
    }

    @Test
    void create_ignoresAPharmacyIdInTheBody_theTokenDecides() throws Exception {
        when(prescriptionService.create(any(CreatePrescriptionRequest.class), eq(SAI_KRUPA))).thenReturn(prescription());
        String sneaky = CREATE_BODY.replace("\"medicationId\": 14,",
                "\"medicationId\": 14, \"pharmacyId\": \"" + NAMMA + "\",");

        mockMvc.perform(post("/api/v1/prescriptions").header("Authorization", pharmacy(SAI_KRUPA))
                        .contentType(MediaType.APPLICATION_JSON).content(sneaky))
                .andExpect(status().isCreated());

        verify(prescriptionService).create(any(CreatePrescriptionRequest.class), eq(SAI_KRUPA));
        verify(prescriptionService, never()).create(any(CreatePrescriptionRequest.class), eq(NAMMA));
    }

    @Test
    void create_withAPatientToken_answers403() throws Exception {
        mockMvc.perform(post("/api/v1/prescriptions").header("Authorization", patient(ROHAN))
                        .contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        verify(prescriptionService, never()).create(any(CreatePrescriptionRequest.class), any(UUID.class));
    }

    @Test
    void create_withAnAdminToken_answers403() throws Exception {
        mockMvc.perform(post("/api/v1/prescriptions").header("Authorization", admin())
                        .contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ read one

    @Test
    void getOne_asThePatientItBelongsTo_answers200() throws Exception {
        theStoredPrescriptionExists();

        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID).header("Authorization", patient(ROHAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prescriptionId").value(RX_ID.toString()))
                .andExpect(jsonPath("$.medication.name").value("Dolo 650"));
    }

    @Test
    void getOne_asAnotherPatient_answers403() throws Exception {
        theStoredPrescriptionExists();

        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID).header("Authorization", patient(PRIYA)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getOne_asThePharmacyThatHoldsIt_answers200() throws Exception {
        theStoredPrescriptionExists();

        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID).header("Authorization", pharmacy(SAI_KRUPA)))
                .andExpect(status().isOk());
    }

    @Test
    void getOne_asAnotherPharmacy_answers403() throws Exception {
        theStoredPrescriptionExists();

        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID).header("Authorization", pharmacy(NAMMA)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getOne_asAService_answers200() throws Exception {
        theStoredPrescriptionExists();

        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID).header("Authorization", service()))
                .andExpect(status().isOk());
    }

    @Test
    void getOne_asAnAdmin_answers403() throws Exception {
        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID).header("Authorization", admin()))
                .andExpect(status().isForbidden());
        verify(prescriptionService, never()).getById(any(UUID.class));
    }

    @Test
    void getOne_thatDoesNotExist_answers404() throws Exception {
        when(prescriptionService.getById(RX_ID)).thenThrow(new ResourceNotFoundException("Prescription not found: " + RX_ID));

        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID).header("Authorization", patient(ROHAN)))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ list by patient

    @Test
    void listByPatient_asThePatient_answers200() throws Exception {
        when(prescriptionService.getByPatient(ROHAN)).thenReturn(List.of(prescription()));

        mockMvc.perform(get("/api/v1/prescriptions").param("patientId", ROHAN.toString())
                        .header("Authorization", patient(ROHAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rxNumber").value("RX-2026-0100"));
    }

    @Test
    void listByPatient_forAnotherPatient_answers403() throws Exception {
        mockMvc.perform(get("/api/v1/prescriptions").param("patientId", ROHAN.toString())
                        .header("Authorization", patient(PRIYA)))
                .andExpect(status().isForbidden());
        verify(prescriptionService, never()).getByPatient(any(UUID.class));
    }

    @Test
    void listByPatient_asAPharmacy_showsOnlyThePrescriptionsHeldAtThatPharmacy() throws Exception {
        when(prescriptionService.getByPatientAtPharmacy(ROHAN, NAMMA)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/prescriptions").param("patientId", ROHAN.toString())
                        .header("Authorization", pharmacy(NAMMA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        verify(prescriptionService).getByPatientAtPharmacy(ROHAN, NAMMA);
        verify(prescriptionService, never()).getByPatient(any(UUID.class));
    }

    @Test
    void listByPatient_asAService_showsEverything() throws Exception {
        when(prescriptionService.getByPatient(ROHAN)).thenReturn(List.of(prescription()));

        mockMvc.perform(get("/api/v1/prescriptions").param("patientId", ROHAN.toString())
                        .header("Authorization", service()))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ the due list: for the reminder service

    @Test
    void due_asAServiceOrAnAdmin_answers200() throws Exception {
        when(prescriptionService.findDue(any(LocalDate.class), any(LocalDate.class), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 50, 0, 0, true));

        mockMvc.perform(get("/api/v1/prescriptions/due").param("from", "2026-11-01").param("to", "2026-12-31")
                        .header("Authorization", service()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/prescriptions/due").param("from", "2026-11-01").param("to", "2026-12-31")
                        .header("Authorization", admin()))
                .andExpect(status().isOk());
    }

    @Test
    void due_asAPatientOrAPharmacy_answers403() throws Exception {
        mockMvc.perform(get("/api/v1/prescriptions/due").param("from", "2026-11-01").param("to", "2026-12-31")
                        .header("Authorization", patient(ROHAN)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/prescriptions/due").param("from", "2026-11-01").param("to", "2026-12-31")
                        .header("Authorization", pharmacy(SAI_KRUPA)))
                .andExpect(status().isForbidden());
        verify(prescriptionService, never()).findDue(any(LocalDate.class), any(LocalDate.class), anyInt(), anyInt());
    }

    // ------------------------------------------------------------------ eligibility

    private RefillEligibilityResponse eligible() {
        return new RefillEligibilityResponse(RX_ID, true, EligibilityReason.ELIGIBLE, "Ready for the first fill",
                FillType.ORIGINAL, ROHAN, SAI_KRUPA, dolo(), 3);
    }

    @Test
    void eligibility_asThePatientAndAsThePharmacyThatHoldIt_answers200() throws Exception {
        theStoredPrescriptionExists();
        when(prescriptionService.checkRefillEligibility(RX_ID)).thenReturn(eligible());

        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID + "/refill-eligibility")
                        .header("Authorization", patient(ROHAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(true));
        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID + "/refill-eligibility")
                        .header("Authorization", pharmacy(SAI_KRUPA)))
                .andExpect(status().isOk());
    }

    @Test
    void eligibility_asAnotherPatientOrPharmacy_answers403() throws Exception {
        theStoredPrescriptionExists();

        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID + "/refill-eligibility")
                        .header("Authorization", patient(PRIYA)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/prescriptions/" + RX_ID + "/refill-eligibility")
                        .header("Authorization", pharmacy(NAMMA)))
                .andExpect(status().isForbidden());
        verify(prescriptionService, never()).checkRefillEligibility(any(UUID.class));
    }

    // ------------------------------------------------------------------ fill: the pharmacy that holds it, or a service

    @Test
    void fill_asThePharmacyThatHoldsIt_answers200_withoutABody() throws Exception {
        theStoredPrescriptionExists();
        when(prescriptionService.recordFill(eq(RX_ID), any())).thenReturn(prescription());

        mockMvc.perform(post("/api/v1/prescriptions/" + RX_ID + "/fill").header("Authorization", pharmacy(SAI_KRUPA)))
                .andExpect(status().isOk());
        verify(prescriptionService).recordFill(eq(RX_ID), any());
    }

    @Test
    void fill_asAnotherPharmacy_answers403_andNothingIsRecorded() throws Exception {
        theStoredPrescriptionExists();

        mockMvc.perform(post("/api/v1/prescriptions/" + RX_ID + "/fill").header("Authorization", pharmacy(NAMMA)))
                .andExpect(status().isForbidden());
        verify(prescriptionService, never()).recordFill(any(UUID.class), any());
    }

    @Test
    void fill_asAPatient_answers403_evenTheOwner() throws Exception {
        mockMvc.perform(post("/api/v1/prescriptions/" + RX_ID + "/fill").header("Authorization", patient(ROHAN)))
                .andExpect(status().isForbidden());
        verify(prescriptionService, never()).recordFill(any(UUID.class), any());
    }

    @Test
    void fill_asAService_answers200() throws Exception {
        theStoredPrescriptionExists();
        when(prescriptionService.recordFill(eq(RX_ID), any())).thenReturn(prescription());

        mockMvc.perform(post("/api/v1/prescriptions/" + RX_ID + "/fill").header("Authorization", service()))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ cancel: the patient or the pharmacy that holds it

    @Test
    void cancel_asThePatientItBelongsTo_answers200() throws Exception {
        theStoredPrescriptionExists();
        when(prescriptionService.cancel(RX_ID)).thenReturn(prescription());

        mockMvc.perform(post("/api/v1/prescriptions/" + RX_ID + "/cancel").header("Authorization", patient(ROHAN)))
                .andExpect(status().isOk());
    }

    @Test
    void cancel_asAnotherPatient_answers403_andNothingIsCancelled() throws Exception {
        theStoredPrescriptionExists();

        mockMvc.perform(post("/api/v1/prescriptions/" + RX_ID + "/cancel").header("Authorization", patient(PRIYA)))
                .andExpect(status().isForbidden());
        verify(prescriptionService, never()).cancel(any(UUID.class));
    }

    @Test
    void cancel_asAnotherPharmacy_answers403() throws Exception {
        theStoredPrescriptionExists();

        mockMvc.perform(post("/api/v1/prescriptions/" + RX_ID + "/cancel").header("Authorization", pharmacy(NAMMA)))
                .andExpect(status().isForbidden());
        verify(prescriptionService, never()).cancel(any(UUID.class));
    }

    // ------------------------------------------------------------------ the operator endpoint

    @Test
    void closeFinished_asAnAdmin_answers200() throws Exception {
        when(prescriptionService.closeFinishedPrescriptions()).thenReturn(new HousekeepingResult(1, 2));

        mockMvc.perform(post("/api/v1/prescriptions/maintenance/close-finished").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expired").value(1))
                .andExpect(jsonPath("$.completed").value(2));
    }

    @Test
    void closeFinished_asAnyoneElse_answers403() throws Exception {
        mockMvc.perform(post("/api/v1/prescriptions/maintenance/close-finished").header("Authorization", pharmacy(SAI_KRUPA)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/prescriptions/maintenance/close-finished").header("Authorization", patient(ROHAN)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/prescriptions/maintenance/close-finished").header("Authorization", service()))
                .andExpect(status().isForbidden());
        verify(prescriptionService, never()).closeFinishedPrescriptions();
    }

    // ------------------------------------------------------------------ the catalogue: any login may read, a pharmacy may add

    @Test
    void medications_anyLoginCanRead() throws Exception {
        when(medicationService.search(any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(dolo()), 0, 20, 1, 1, true));

        mockMvc.perform(get("/api/v1/medications").header("Authorization", patient(ROHAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Dolo 650"));
    }

    private static final String MEDICATION_BODY = """
            { "productCode": "IN-MED-0101", "name": "Crocin 500", "genericName": "paracetamol",
              "strength": "500 mg", "form": "tablet", "isControlled": false }
            """;

    @Test
    void medications_aPharmacyCanAdd_aPatientCannot() throws Exception {
        when(medicationService.create(any(CreateMedicationRequest.class))).thenReturn(dolo());

        mockMvc.perform(post("/api/v1/medications").header("Authorization", pharmacy(SAI_KRUPA))
                        .contentType(MediaType.APPLICATION_JSON).content(MEDICATION_BODY))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/medications").header("Authorization", patient(ROHAN))
                        .contentType(MediaType.APPLICATION_JSON).content(MEDICATION_BODY))
                .andExpect(status().isForbidden());
        verify(medicationService).create(any(CreateMedicationRequest.class));
    }

    @Test
    void prescribers_aPharmacyCanAdd_aPatientCannot() throws Exception {
        when(prescriberService.create(any(CreatePrescriberRequest.class)))
                .thenReturn(new PrescriberResponse(7L, "KMC/2012/20202", "Kavya", "Rao", null));
        String body = "{\"registrationNumber\":\"KMC/2012/20202\",\"firstName\":\"Kavya\",\"lastName\":\"Rao\"}";

        mockMvc.perform(post("/api/v1/prescribers").header("Authorization", pharmacy(SAI_KRUPA))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/prescribers").header("Authorization", patient(ROHAN))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        verify(prescriberService).create(any(CreatePrescriberRequest.class));
    }

    @Test
    void upcoming_isForPatientsOnly_andUsesThePatientIdFromTheToken() throws Exception {
        when(prescriptionService.upcomingRefills(eq(ROHAN), eq(30))).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/prescriptions/upcoming").header("Authorization", patient(ROHAN)))
                .andExpect(status().isOk());
        verify(prescriptionService).upcomingRefills(ROHAN, 30);
        mockMvc.perform(get("/api/v1/prescriptions/upcoming").header("Authorization", pharmacy(SAI_KRUPA)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/prescriptions/upcoming").header("Authorization", admin()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/prescriptions/upcoming")).andExpect(status().isUnauthorized());
    }
}
