package com.chirag.prescriptionservice.mapper;

import com.chirag.prescriptionservice.dto.response.MedicationResponse;
import com.chirag.prescriptionservice.entity.Medication;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PrescriptionMapperTest {

    @Test
    void medication_turnsEachLineOfTheInfoTextIntoAListItem() {
        Medication medication = Medication.builder().medicationId(14L).productCode("IN-MED-0014").name("Dolo 650")
                .genericName("paracetamol").strength("650 mg").form("tablet").drugKey("paracetamol:650mg:tablet")
                .about("Brings down fever.")
                .uses("Fever\nHeadache\n")
                .howToTake("  Swallow with water \n\n After food")
                .sideEffects(null)
                .warnings("   ")
                .build();

        MedicationResponse response = PrescriptionMapper.toResponse(medication);

        assertThat(response.about()).isEqualTo("Brings down fever.");
        assertThat(response.uses()).containsExactly("Fever", "Headache");
        assertThat(response.howToTake()).containsExactly("Swallow with water", "After food");
        assertThat(response.sideEffects()).isEmpty();
        assertThat(response.warnings()).isEmpty();
    }
}
