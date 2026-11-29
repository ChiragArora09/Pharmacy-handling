package com.chirag.prescriptionservice.controller;

import com.chirag.common.security.CommonSecurityAutoConfiguration;
import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.Role;
import com.chirag.prescriptionservice.dto.response.MedicationResponse;
import com.chirag.prescriptionservice.exception.ResourceNotFoundException;
import com.chirag.prescriptionservice.service.MedicationService;
import com.chirag.prescriptionservice.service.PrescriptionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The /internal endpoints are for other services (SERVICE login) and the operator (ADMIN login).
// Patients and pharmacies are refused.
@WebMvcTest(InternalController.class)
@Import(CommonSecurityAutoConfiguration.class)
@TestPropertySource(properties = "app.security.jwt.secret=" + TestTokens.SECRET)
class InternalControllerSecurityTest {

    private static final UUID RX_ID = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtIssuer issuer;
    @MockBean
    private PrescriptionService prescriptionService;
    @MockBean
    private MedicationService medicationService;

    @Test
    void noToken_is401() throws Exception {
        mockMvc.perform(post("/internal/prescriptions/" + RX_ID + "/pause-reminders")).andExpect(status().isUnauthorized());
    }

    @Test
    void patientsAndPharmacies_areRefused() throws Exception {
        String patient = TestTokens.bearer(issuer, Role.PATIENT, ROHAN, null);
        String pharmacy = TestTokens.bearer(issuer, Role.PHARMACY, null, SAI_KRUPA);
        for (String token : new String[]{patient, pharmacy}) {
            mockMvc.perform(post("/internal/prescriptions/" + RX_ID + "/pause-reminders").header("Authorization", token)).andExpect(status().isForbidden());
            mockMvc.perform(post("/internal/prescriptions/" + RX_ID + "/resume-reminders").header("Authorization", token)).andExpect(status().isForbidden());
            mockMvc.perform(get("/internal/medications/by-drug-key").param("drugKey", "paracetamol:650mg:tablet").header("Authorization", token))
                    .andExpect(status().isForbidden());
        }
        verify(prescriptionService, never()).pauseReminders(any());
        verify(prescriptionService, never()).resumeReminders(any());
    }

    @Test
    void aServiceLogin_andAdmin_mayPauseAndResume() throws Exception {
        for (Role role : new Role[]{Role.SERVICE, Role.ADMIN}) {
            String token = TestTokens.bearer(issuer, role, null, null);
            mockMvc.perform(post("/internal/prescriptions/" + RX_ID + "/pause-reminders").header("Authorization", token)).andExpect(status().isOk());
            mockMvc.perform(post("/internal/prescriptions/" + RX_ID + "/resume-reminders").header("Authorization", token)).andExpect(status().isOk());
        }
        // Called once by the SERVICE login and once by the ADMIN login.
        verify(prescriptionService, times(2)).pauseReminders(RX_ID);
        verify(prescriptionService, times(2)).resumeReminders(RX_ID);
    }

    @Test
    void drugKeyCheck_is200ForAKnownKey_and404ForAnUnknownOne() throws Exception {
        String token = TestTokens.bearer(issuer, Role.SERVICE, null, null);
        when(medicationService.getByDrugKey("paracetamol:650mg:tablet")).thenReturn(org.mockito.Mockito.mock(MedicationResponse.class));
        when(medicationService.getByDrugKey("nothing:1mg:tablet")).thenThrow(new ResourceNotFoundException("No medication with the drug key: nothing:1mg:tablet"));

        mockMvc.perform(get("/internal/medications/by-drug-key").param("drugKey", "paracetamol:650mg:tablet").header("Authorization", token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/internal/medications/by-drug-key").param("drugKey", "nothing:1mg:tablet").header("Authorization", token))
                .andExpect(status().isNotFound());
    }
}
