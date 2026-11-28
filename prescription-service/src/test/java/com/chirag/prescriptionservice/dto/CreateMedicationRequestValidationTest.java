package com.chirag.prescriptionservice.dto;

import com.chirag.prescriptionservice.dto.request.CreateMedicationRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

// Creating a medication needs productCode, name, genericName, strength and form.
// isControlled is the only optional field.
class CreateMedicationRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    private static Set<String> fieldsWithProblems(CreateMedicationRequest request) {
        Set<ConstraintViolation<CreateMedicationRequest>> violations = validator.validate(request);
        return violations.stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    void aCompleteRequest_isValid() {
        assertThat(fieldsWithProblems(
                new CreateMedicationRequest("IN-MED-0101", "Crocin 500", "paracetamol", "500 mg", "tablet", null))).isEmpty();
    }

    @Test
    void isControlled_isOptional() {
        assertThat(fieldsWithProblems(
                new CreateMedicationRequest("IN-MED-0102", "Alprax 0.25", "alprazolam", "0.25 mg", "tablet", true))).isEmpty();
    }

    @Test
    void genericName_isRequired() {
        assertThat(fieldsWithProblems(
                new CreateMedicationRequest("IN-MED-0101", "Crocin 500", null, "500 mg", "tablet", null)))
                .containsExactly("genericName");
    }

    @Test
    void strength_isRequired() {
        assertThat(fieldsWithProblems(
                new CreateMedicationRequest("IN-MED-0101", "Crocin 500", "paracetamol", null, "tablet", null)))
                .containsExactly("strength");
    }

    @Test
    void form_isRequired() {
        assertThat(fieldsWithProblems(
                new CreateMedicationRequest("IN-MED-0101", "Crocin 500", "paracetamol", "500 mg", null, null)))
                .containsExactly("form");
    }

    @Test
    void blankValues_countAsMissing() {
        assertThat(fieldsWithProblems(
                new CreateMedicationRequest("IN-MED-0101", "Crocin 500", "   ", "", " ", null)))
                .containsExactly("form", "genericName", "strength");
    }

    @Test
    void everythingMissing_reportsAllFiveFields() {
        assertThat(fieldsWithProblems(new CreateMedicationRequest(null, null, null, null, null, null)))
                .containsExactly("form", "genericName", "name", "productCode", "strength");
    }

    @Test
    void aProductCodeLongerThanTheColumn_isReported() {
        assertThat(fieldsWithProblems(
                new CreateMedicationRequest("IN-MED-0101-TOO-LONG-X", "Crocin 500", "paracetamol", "500 mg", "tablet", null)))
                .containsExactly("productCode");
    }
}
