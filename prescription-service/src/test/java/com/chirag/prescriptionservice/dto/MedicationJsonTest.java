package com.chirag.prescriptionservice.dto;

import com.chirag.prescriptionservice.dto.request.CreateMedicationRequest;
import com.chirag.prescriptionservice.dto.response.MedicationResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// The JSON name of the controlled flag is isControlled, in both directions.
class MedicationJsonTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void response_hasIsControlledAndTheDrugKey() throws Exception {
        MedicationResponse response = new MedicationResponse(
                16L, "IN-MED-0016", "Alprax 0.5", "alprazolam", "0.5 mg", "tablet", true, "alprazolam:0.5mg:tablet");

        JsonNode json = mapper.readTree(mapper.writeValueAsString(response));

        assertThat(json.get("isControlled").asBoolean()).isTrue();
        assertThat(json.has("controlled")).isFalse();
        assertThat(json.get("drugKey").asText()).isEqualTo("alprazolam:0.5mg:tablet");
        assertThat(json.get("productCode").asText()).isEqualTo("IN-MED-0016");
        assertThat(json.get("medicationId").asLong()).isEqualTo(16L);
    }

    @Test
    void response_carriesTheInformationLists() throws Exception {
        MedicationResponse response = new MedicationResponse(
                14L, "IN-MED-0014", "Dolo 650", "paracetamol", "650 mg", "tablet", false, "paracetamol:650mg:tablet",
                "Brings down fever.", java.util.List.of("Fever", "Headache"), java.util.List.of("After food"),
                java.util.List.of("Rash"), java.util.List.of("Too much harms the liver"));

        JsonNode json = mapper.readTree(mapper.writeValueAsString(response));

        assertThat(json.get("about").asText()).isEqualTo("Brings down fever.");
        assertThat(json.get("uses")).hasSize(2);
        assertThat(json.get("howToTake").get(0).asText()).isEqualTo("After food");
        assertThat(json.get("sideEffects").get(0).asText()).isEqualTo("Rash");
        assertThat(json.get("warnings").get(0).asText()).isEqualTo("Too much harms the liver");
    }

    @Test
    void response_withoutInformation_hasEmptyListsAndNoAbout() throws Exception {
        MedicationResponse response = new MedicationResponse(
                1L, "IN-MED-0001", "X", "y", "1 mg", "tablet", false, "y:1mg:tablet");

        JsonNode json = mapper.readTree(mapper.writeValueAsString(response));

        assertThat(json.get("uses").isArray()).isTrue();
        assertThat(json.get("uses")).isEmpty();
        assertThat(json.get("about").isNull()).isTrue();
    }

    @Test
    void request_readsIsControlled() throws Exception {
        CreateMedicationRequest request = mapper.readValue("""
                {"productCode":"IN-MED-0102","name":"Alprax 0.25","genericName":"alprazolam",
                 "strength":"0.25 mg","form":"tablet","isControlled":true}
                """, CreateMedicationRequest.class);

        assertThat(request.controlled()).isTrue();
        assertThat(request.genericName()).isEqualTo("alprazolam");
        assertThat(request.strength()).isEqualTo("0.25 mg");
        assertThat(request.form()).isEqualTo("tablet");
    }

    @Test
    void request_stillAcceptsTheOldNameControlled() throws Exception {
        CreateMedicationRequest request = mapper.readValue("""
                {"productCode":"IN-MED-0102","name":"Alprax 0.25","genericName":"alprazolam",
                 "strength":"0.25 mg","form":"tablet","controlled":true}
                """, CreateMedicationRequest.class);

        assertThat(request.controlled()).isTrue();
    }

    @Test
    void request_withoutTheFlag_leavesItEmpty() throws Exception {
        CreateMedicationRequest request = mapper.readValue("""
                {"productCode":"IN-MED-0101","name":"Crocin 500","genericName":"paracetamol",
                 "strength":"500 mg","form":"tablet"}
                """, CreateMedicationRequest.class);

        assertThat(request.controlled()).isNull();
    }
}
