package com.chirag.prescriptionservice.controller;

import com.chirag.common.security.CommonSecurityAutoConfiguration;
import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.Role;
import com.chirag.prescriptionservice.dto.response.RenewalResponse;
import com.chirag.prescriptionservice.entity.RenewalRequest.Status;
import com.chirag.prescriptionservice.service.RenewalService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Who may call the renewal endpoints, with real tokens and the real security filter chain. The service is a mock.
@WebMvcTest(RenewalController.class)
@Import(CommonSecurityAutoConfiguration.class)
@TestPropertySource(properties = "app.security.jwt.secret=" + TestTokens.SECRET)
class RenewalControllerSecurityTest {

    private static final UUID RX_ID = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final UUID RENEWAL_ID = UUID.fromString("c0000000-0000-4000-8000-000000000001");
    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");

    private static final String ASK_BODY = "{\"prescriptionId\": \"" + RX_ID + "\", \"note\": \"Please renew\"}";
    private static final String DECLINE_BODY = "{\"decision\": \"DECLINE\", \"expectedVersion\": 0, \"decisionNote\": \"See your doctor\"}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtIssuer jwtIssuer;

    @MockBean
    private RenewalService renewalService;

    private static RenewalResponse sample() {
        return new RenewalResponse(RENEWAL_ID, RX_ID, "RX-2026-0001", "Dolo 650", ROHAN, SAI_KRUPA, Status.PENDING,
                "Please renew", null, null, LocalDateTime.of(2026, 11, 23, 9, 0), null, 0L);
    }

    private String patient() {
        return TestTokens.bearer(jwtIssuer, Role.PATIENT, ROHAN, null);
    }

    private String pharmacy() {
        return TestTokens.bearer(jwtIssuer, Role.PHARMACY, null, SAI_KRUPA);
    }

    @Test
    void noToken_is401() throws Exception {
        mockMvc.perform(get("/api/v1/renewals")).andExpect(status().isUnauthorized());
    }

    @Test
    void patientAsks_is201() throws Exception {
        when(renewalService.request(any(), any())).thenReturn(sample());

        mockMvc.perform(post("/api/v1/renewals").header("Authorization", patient())
                        .contentType(MediaType.APPLICATION_JSON).content(ASK_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void pharmacyCannotAsk_is403() throws Exception {
        mockMvc.perform(post("/api/v1/renewals").header("Authorization", pharmacy())
                        .contentType(MediaType.APPLICATION_JSON).content(ASK_BODY))
                .andExpect(status().isForbidden());
        verify(renewalService, never()).request(any(), any());
    }

    @Test
    void askWithoutPrescriptionId_is400() throws Exception {
        mockMvc.perform(post("/api/v1/renewals").header("Authorization", patient())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void patientAndPharmacyCanList_adminCannot() throws Exception {
        when(renewalService.list(any(), eq(null))).thenReturn(List.of(sample()));

        mockMvc.perform(get("/api/v1/renewals").header("Authorization", patient()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].renewalId").value(RENEWAL_ID.toString()));
        mockMvc.perform(get("/api/v1/renewals").header("Authorization", pharmacy())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/renewals").header("Authorization", TestTokens.bearer(jwtIssuer, Role.ADMIN, null, null)))
                .andExpect(status().isForbidden());
    }

    @Test
    void cancel_isForPatientsOnly() throws Exception {
        when(renewalService.cancel(any(), eq(RENEWAL_ID))).thenReturn(sample());

        mockMvc.perform(post("/api/v1/renewals/" + RENEWAL_ID + "/cancel").header("Authorization", patient()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/renewals/" + RENEWAL_ID + "/cancel").header("Authorization", pharmacy()))
                .andExpect(status().isForbidden());
    }

    @Test
    void decision_isForPharmaciesOnly() throws Exception {
        when(renewalService.decide(any(), eq(RENEWAL_ID), any())).thenReturn(sample());

        mockMvc.perform(post("/api/v1/renewals/" + RENEWAL_ID + "/decision").header("Authorization", pharmacy())
                        .contentType(MediaType.APPLICATION_JSON).content(DECLINE_BODY))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/renewals/" + RENEWAL_ID + "/decision").header("Authorization", patient())
                        .contentType(MediaType.APPLICATION_JSON).content(DECLINE_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void decisionWithoutExpectedVersion_is400() throws Exception {
        mockMvc.perform(post("/api/v1/renewals/" + RENEWAL_ID + "/decision").header("Authorization", pharmacy())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\": \"DECLINE\"}"))
                .andExpect(status().isBadRequest());
    }
}
