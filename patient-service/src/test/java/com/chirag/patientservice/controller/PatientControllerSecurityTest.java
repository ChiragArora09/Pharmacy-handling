package com.chirag.patientservice.controller;

import com.chirag.common.security.CommonSecurityAutoConfiguration;
import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.Role;
import com.chirag.patientservice.dto.response.ContactResponse;
import com.chirag.patientservice.dto.request.AddInsuranceRequest;
import com.chirag.patientservice.dto.response.InsuranceResponse;
import com.chirag.patientservice.dto.response.PatientStatusResponse;
import com.chirag.patientservice.dto.response.PatientLookupResponse;
import com.chirag.patientservice.dto.response.PatientResponse;
import com.chirag.patientservice.dto.response.PreferenceResponse;
import com.chirag.patientservice.entity.NotificationPreference.Channel;
import com.chirag.patientservice.service.AccountService;
import com.chirag.patientservice.service.InsuranceService;
import com.chirag.patientservice.service.PatientService;
import com.chirag.patientservice.service.PreferenceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Who may do what, with real tokens and the real security filter chain. The services are mocks.
@WebMvcTest({PatientController.class, InternalPatientController.class})
@Import(CommonSecurityAutoConfiguration.class)
@TestPropertySource(properties = "app.security.jwt.secret=" + TestTokens.SECRET)
class PatientControllerSecurityTest {

    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PRIYA = UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID PHARMACY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtIssuer jwtIssuer;

    @MockBean
    private PatientService patientService;

    @MockBean
    private PreferenceService preferenceService;

    @MockBean
    private InsuranceService insuranceService;

    @MockBean
    private AccountService accountService;

    private String patientToken(UUID patientId) {
        return TestTokens.bearer(jwtIssuer, Role.PATIENT, patientId, null);
    }

    private String pharmacyToken() {
        return TestTokens.bearer(jwtIssuer, Role.PHARMACY, null, PHARMACY_ID);
    }

    private PatientResponse rohan() {
        return new PatientResponse(ROHAN, "Rohan", "Mehta", LocalDate.of(1985, 6, 14),
                "rohan.mehta@demo.test", "+91 98765 43210", PHARMACY_ID);
    }

    // ------------------------------------------------------------------ profile: a patient sees only their own

    @Test
    void profile_ownIdWithOwnToken_answers200() throws Exception {
        when(patientService.getProfile(ROHAN)).thenReturn(rohan());

        mockMvc.perform(get("/api/v1/patients/" + ROHAN).header("Authorization", patientToken(ROHAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patientId").value(ROHAN.toString()))
                .andExpect(jsonPath("$.firstName").value("Rohan"));
    }

    @Test
    void profile_anotherPatientsId_answers403_andTheServiceIsNeverAsked() throws Exception {
        mockMvc.perform(get("/api/v1/patients/" + ROHAN).header("Authorization", patientToken(PRIYA)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.path").value("/api/v1/patients/" + ROHAN));
        verify(patientService, never()).getProfile(any(UUID.class));
    }

    @Test
    void profile_withoutAToken_answers401() throws Exception {
        mockMvc.perform(get("/api/v1/patients/" + ROHAN)).andExpect(status().isUnauthorized());
    }

    @Test
    void profile_withAPharmacyToken_answers403() throws Exception {
        mockMvc.perform(get("/api/v1/patients/" + ROHAN).header("Authorization", pharmacyToken()))
                .andExpect(status().isForbidden());
        verify(patientService, never()).getProfile(any(UUID.class));
    }

    @Test
    void profileUpdate_ofAnotherPatient_answers403() throws Exception {
        String body = "{\"firstName\":\"Rohan\",\"lastName\":\"Mehta\"}";

        mockMvc.perform(put("/api/v1/patients/" + ROHAN).header("Authorization", patientToken(PRIYA))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        verify(patientService, never()).updateProfile(any(UUID.class), any());
    }

    // ------------------------------------------------------------------ the pharmacy's lookup by email

    @Test
    void lookup_withAPharmacyToken_findsThePatient() throws Exception {
        when(patientService.lookupByEmail("rohan.mehta@demo.test"))
                .thenReturn(new PatientLookupResponse(ROHAN, "Rohan", "Mehta"));

        mockMvc.perform(get("/api/v1/patients/lookup").param("email", "rohan.mehta@demo.test")
                        .header("Authorization", pharmacyToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patientId").value(ROHAN.toString()))
                .andExpect(jsonPath("$.lastName").value("Mehta"));
    }

    @Test
    void lookup_withAPatientToken_answers403() throws Exception {
        mockMvc.perform(get("/api/v1/patients/lookup").param("email", "rohan.mehta@demo.test")
                        .header("Authorization", patientToken(PRIYA)))
                .andExpect(status().isForbidden());
        verify(patientService, never()).lookupByEmail(any());
    }

    @Test
    void lookup_withoutAToken_answers401() throws Exception {
        mockMvc.perform(get("/api/v1/patients/lookup").param("email", "rohan.mehta@demo.test"))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ preferences

    @Test
    void preferences_ownList_answers200() throws Exception {
        when(preferenceService.list(ROHAN)).thenReturn(List.of(
                new PreferenceResponse(Channel.EMAIL, true, 2),
                new PreferenceResponse(Channel.SMS, false, 3),
                new PreferenceResponse(Channel.PUSH, false, 3)));

        mockMvc.perform(get("/api/v1/patients/" + ROHAN + "/preferences").header("Authorization", patientToken(ROHAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].channel").value("EMAIL"))
                .andExpect(jsonPath("$[0].reminderDaysBefore").value(2));
    }

    @Test
    void preferences_anotherPatientsList_answers403() throws Exception {
        mockMvc.perform(get("/api/v1/patients/" + ROHAN + "/preferences").header("Authorization", patientToken(PRIYA)))
                .andExpect(status().isForbidden());
        verify(preferenceService, never()).list(any(UUID.class));
    }

    @Test
    void preferences_updateWithTwoDays_answers200() throws Exception {
        when(preferenceService.update(eq(ROHAN), eq(Channel.SMS), any()))
                .thenReturn(new PreferenceResponse(Channel.SMS, true, 2));

        mockMvc.perform(put("/api/v1/patients/" + ROHAN + "/preferences/SMS").header("Authorization", patientToken(ROHAN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true,\"reminderDaysBefore\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channel").value("SMS"))
                .andExpect(jsonPath("$.reminderDaysBefore").value(2));
    }

    @Test
    void preferences_updateWithNineDays_answers400() throws Exception {
        mockMvc.perform(put("/api/v1/patients/" + ROHAN + "/preferences/SMS").header("Authorization", patientToken(ROHAN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true,\"reminderDaysBefore\":9}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("reminderDaysBefore: must be between 1 and 7")));
        verify(preferenceService, never()).update(any(UUID.class), any(Channel.class), any());
    }

    // ------------------------------------------------------------------ insurance

    @Test
    void insurance_addToOwnList_answers201() throws Exception {
        when(insuranceService.add(eq(ROHAN), any()))
                .thenReturn(new InsuranceResponse(7L, "Star Health", "P/191212/01/2026/004321", LocalDate.of(2026, 4, 1)));
        String body = "{\"insurerName\":\"Star Health\",\"policyNumber\":\"P/191212/01/2026/004321\",\"effectiveDate\":\"2026-04-01\"}";

        mockMvc.perform(post("/api/v1/patients/" + ROHAN + "/insurance").header("Authorization", patientToken(ROHAN))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.planId").value(7))
                .andExpect(jsonPath("$.insurerName").value("Star Health"));
    }

    @Test
    void insurance_deleteFromAnotherPatientsList_answers403() throws Exception {
        mockMvc.perform(delete("/api/v1/patients/" + ROHAN + "/insurance/7").header("Authorization", patientToken(PRIYA)))
                .andExpect(status().isForbidden());
        verify(insuranceService, never()).delete(any(UUID.class), any(Long.class));
    }

    @Test
    void insurance_deleteOwn_answers204() throws Exception {
        mockMvc.perform(delete("/api/v1/patients/" + ROHAN + "/insurance/7").header("Authorization", patientToken(ROHAN)))
                .andExpect(status().isNoContent());
        verify(insuranceService).delete(ROHAN, 7L);
    }

    // ------------------------------------------------------------------ internal: for other services

    private ContactResponse contact() {
        return new ContactResponse(ROHAN, "Rohan", "Mehta", "rohan.mehta@demo.test", "+91 98765 43210", true,
                List.of(new PreferenceResponse(Channel.EMAIL, true, 2)));
    }

    @Test
    void internalContact_withAServiceToken_answers200() throws Exception {
        when(patientService.contactFor(ROHAN)).thenReturn(contact());

        mockMvc.perform(get("/internal/patients/" + ROHAN + "/contact")
                        .header("Authorization", TestTokens.bearer(jwtIssuer, Role.SERVICE, null, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("rohan.mehta@demo.test"))
                .andExpect(jsonPath("$.preferences[0].channel").value("EMAIL"));
    }

    @Test
    void internalContact_withAnAdminToken_answers200() throws Exception {
        when(patientService.contactFor(ROHAN)).thenReturn(contact());

        mockMvc.perform(get("/internal/patients/" + ROHAN + "/contact")
                        .header("Authorization", TestTokens.bearer(jwtIssuer, Role.ADMIN, null, null)))
                .andExpect(status().isOk());
    }

    @Test
    void internalContact_withAPatientToken_answers403() throws Exception {
        mockMvc.perform(get("/internal/patients/" + ROHAN + "/contact").header("Authorization", patientToken(ROHAN)))
                .andExpect(status().isForbidden());
        verify(patientService, never()).contactFor(any(UUID.class));
    }

    @Test
    void internalContact_withAPharmacyToken_answers403() throws Exception {
        mockMvc.perform(get("/internal/patients/" + ROHAN + "/contact").header("Authorization", pharmacyToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    void internalContact_withoutAToken_answers401() throws Exception {
        mockMvc.perform(get("/internal/patients/" + ROHAN + "/contact")).andExpect(status().isUnauthorized());
    }

    @Test
    void insuranceUpdate_ownPolicy_answers200_anotherPatientAnswers403() throws Exception {
        String body = "{\"insurerName\":\"HDFC ERGO\",\"policyNumber\":\"P/1/2\",\"effectiveDate\":\"2026-05-01\"}";
        when(insuranceService.update(eq(ROHAN), eq(5L), any(AddInsuranceRequest.class)))
                .thenReturn(new InsuranceResponse(5L, "HDFC ERGO", "P/1/2", LocalDate.of(2026, 5, 1)));

        mockMvc.perform(put("/api/v1/patients/" + ROHAN + "/insurance/5").header("Authorization", patientToken(ROHAN))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.insurerName").value("HDFC ERGO"));
        mockMvc.perform(put("/api/v1/patients/" + ROHAN + "/insurance/5").header("Authorization", patientToken(PRIYA))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/patients/" + ROHAN + "/insurance/5").header("Authorization", pharmacyToken())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void deactivate_ownAccount_answers204_anotherPatientOrAPharmacyAnswers403() throws Exception {
        String body = "{\"password\":\"Demo@12345\"}";

        mockMvc.perform(post("/api/v1/patients/" + ROHAN + "/deactivate").header("Authorization", patientToken(ROHAN))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isNoContent());
        verify(accountService).deactivate(ROHAN, "Demo@12345");
        mockMvc.perform(post("/api/v1/patients/" + ROHAN + "/deactivate").header("Authorization", patientToken(PRIYA))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/patients/" + ROHAN + "/deactivate").header("Authorization", pharmacyToken())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/patients/" + ROHAN + "/deactivate").header("Authorization", patientToken(ROHAN))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void internalStatus_isForServicesAndAdmin_notForPatientsOrPharmacies() throws Exception {
        when(patientService.statusOf(ROHAN)).thenReturn(new PatientStatusResponse(ROHAN, true));

        mockMvc.perform(get("/internal/patients/" + ROHAN + "/status").header("Authorization", TestTokens.bearer(jwtIssuer, Role.SERVICE, null, null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        mockMvc.perform(get("/internal/patients/" + ROHAN + "/status").header("Authorization", patientToken(ROHAN)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/internal/patients/" + ROHAN + "/status").header("Authorization", pharmacyToken()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/internal/patients/" + ROHAN + "/status")).andExpect(status().isUnauthorized());
    }
}
