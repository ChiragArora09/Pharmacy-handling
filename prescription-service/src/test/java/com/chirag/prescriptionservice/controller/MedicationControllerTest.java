package com.chirag.prescriptionservice.controller;

import com.chirag.prescriptionservice.dto.request.CreateMedicationRequest;
import com.chirag.prescriptionservice.dto.response.MedicationResponse;
import com.chirag.prescriptionservice.dto.response.PageResponse;
import com.chirag.prescriptionservice.exception.ConflictException;
import com.chirag.prescriptionservice.exception.ResourceNotFoundException;
import com.chirag.prescriptionservice.service.MedicationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Only the web layer is started (JSON in and out, validation, error answers). The service is a mock.
// The login check is switched off here (addFilters = false): this test is about the JSON, not about who is calling.
// Who may call what is tested in PrescriptionControllerSecurityTest.
@WebMvcTest(MedicationController.class)
@AutoConfigureMockMvc(addFilters = false)
class MedicationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private MedicationService medicationService;

    private static final String COMPLETE_BODY = """
            {
              "productCode": "IN-MED-0101",
              "name": "Crocin 500",
              "genericName": "paracetamol",
              "strength": "500 mg",
              "form": "tablet",
              "isControlled": false
            }
            """;

    private static MedicationResponse crocin() {
        return new MedicationResponse(101L, "IN-MED-0101", "Crocin 500", "paracetamol", "500 mg", "tablet",
                false, "paracetamol:500mg:tablet");
    }

    @Test
    void create_withAllFields_answers201WithTheDrugKeyAndIsControlled() throws Exception {
        when(medicationService.create(any(CreateMedicationRequest.class))).thenReturn(crocin());

        mockMvc.perform(post("/api/v1/medications").contentType(MediaType.APPLICATION_JSON).content(COMPLETE_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.medicationId").value(101))
                .andExpect(jsonPath("$.productCode").value("IN-MED-0101"))
                .andExpect(jsonPath("$.drugKey").value("paracetamol:500mg:tablet"))
                .andExpect(jsonPath("$.isControlled").value(false));
    }

    @Test
    void create_withoutGenericNameStrengthAndForm_answers400AndNamesThem() throws Exception {
        String body = """
                {"productCode": "IN-MED-0101", "name": "Crocin 500"}
                """;

        mockMvc.perform(post("/api/v1/medications").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message", containsString("genericName")))
                .andExpect(jsonPath("$.message", containsString("strength")))
                .andExpect(jsonPath("$.message", containsString("form")));

        verify(medicationService, never()).create(any(CreateMedicationRequest.class));
    }

    @Test
    void create_withAnEmptyBody_answers400() throws Exception {
        mockMvc.perform(post("/api/v1/medications").contentType(MediaType.APPLICATION_JSON).content(""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_withATakenProductCode_answers409() throws Exception {
        when(medicationService.create(any(CreateMedicationRequest.class)))
                .thenThrow(new ConflictException("A medication with product code IN-MED-0101 already exists"));

        mockMvc.perform(post("/api/v1/medications").contentType(MediaType.APPLICATION_JSON).content(COMPLETE_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A medication with product code IN-MED-0101 already exists"));
    }

    @Test
    void create_withTheOldNameControlled_isStillReadAsControlled() throws Exception {
        when(medicationService.create(any(CreateMedicationRequest.class))).thenReturn(crocin());
        String body = """
                {"productCode": "IN-MED-0102", "name": "Alprax 0.25", "genericName": "alprazolam",
                 "strength": "0.25 mg", "form": "tablet", "controlled": true}
                """;

        mockMvc.perform(post("/api/v1/medications").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());

        ArgumentCaptor<CreateMedicationRequest> sent = ArgumentCaptor.forClass(CreateMedicationRequest.class);
        verify(medicationService).create(sent.capture());
        assertThat(sent.getValue().controlled()).isTrue();
    }

    @Test
    void search_answersOnePageWithTheTotals() throws Exception {
        when(medicationService.search("dolo", 0, 20))
                .thenReturn(new PageResponse<>(List.of(crocin()), 0, 20, 1, 1, true));

        mockMvc.perform(get("/api/v1/medications").param("query", "dolo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Crocin 500"))
                .andExpect(jsonPath("$.content[0].isControlled").value(false))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void getById_unknown_answers404WithTheMessage() throws Exception {
        when(medicationService.getById(999L)).thenThrow(new ResourceNotFoundException("Medication not found: 999"));

        mockMvc.perform(get("/api/v1/medications/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Medication not found: 999"));
    }

    @Test
    void getById_withAnIdThatIsNotANumber_answers400() throws Exception {
        mockMvc.perform(get("/api/v1/medications/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Invalid value for 'id'")));
    }
}
