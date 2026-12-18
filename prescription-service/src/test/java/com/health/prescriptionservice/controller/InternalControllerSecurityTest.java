package com.health.prescriptionservice.controller;

import com.health.common.security.CommonSecurityAutoConfiguration;
import com.health.common.security.JwtIssuer;
import com.health.common.security.Role;
import com.health.prescriptionservice.dto.response.MedicationResponse;
import com.health.prescriptionservice.exception.ResourceNotFoundException;
import com.health.prescriptionservice.service.MedicationService;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
    private MedicationService medicationService;

    @Test
    void noToken_is401() throws Exception {
        mockMvc.perform(get("/internal/medications/by-drug-key").param("drugKey", "paracetamol:650mg:tablet")).andExpect(status().isUnauthorized());
    }

    @Test
    void patientsAndPharmacies_areRefused() throws Exception {
        for (String token : new String[]{
                TestTokens.bearer(issuer, Role.PATIENT, ROHAN, null),
                TestTokens.bearer(issuer, Role.PHARMACY, null, SAI_KRUPA)}) {
            mockMvc.perform(get("/internal/medications/by-drug-key").param("drugKey", "paracetamol:650mg:tablet").header("Authorization", token))
                    .andExpect(status().isForbidden());
        }
        verify(medicationService, never()).getByDrugKey(any());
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
