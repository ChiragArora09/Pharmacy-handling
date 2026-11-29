package com.chirag.patientservice.service;

import com.chirag.patientservice.dto.request.AddInsuranceRequest;
import com.chirag.patientservice.dto.response.InsuranceResponse;
import com.chirag.patientservice.entity.InsurancePlan;
import com.chirag.patientservice.entity.Patient;
import com.chirag.patientservice.exception.ResourceNotFoundException;
import com.chirag.patientservice.repository.InsurancePlanRepository;
import com.chirag.patientservice.repository.PatientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InsuranceServiceTest {

    private static final UUID PATIENT_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");

    private PatientRepository patientRepository;
    private InsurancePlanRepository planRepository;
    private InsuranceService service;
    private Patient patient;

    @BeforeEach
    void setUp() {
        patientRepository = mock(PatientRepository.class);
        planRepository = mock(InsurancePlanRepository.class);
        service = new InsuranceService(patientRepository, planRepository);
        patient = Patient.builder().patientId(PATIENT_ID).firstName("Rohan").lastName("Mehta").build();
        when(planRepository.save(any(InsurancePlan.class))).thenAnswer(call -> {
            InsurancePlan plan = call.getArgument(0);
            plan.setId(7L);
            return plan;
        });
    }

    private InsurancePlan starHealth() {
        return InsurancePlan.builder().id(5L).patient(patient)
                .insurerName("Star Health").policyNumber("P/191212/01/2026/004321")
                .effectiveDate(LocalDate.of(2026, 4, 1)).build();
    }

    @Test
    void list_showsThePatientsPolicies_inTheOrderTheRepositoryGives() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(planRepository.findByPatient_PatientIdOrderByEffectiveDateDescIdDesc(PATIENT_ID))
                .thenReturn(List.of(starHealth()));

        List<InsuranceResponse> list = service.list(PATIENT_ID);

        assertThat(list).containsExactly(
                new InsuranceResponse(5L, "Star Health", "P/191212/01/2026/004321", LocalDate.of(2026, 4, 1)));
    }

    @Test
    void list_ofAnUnknownPatient_isNotFound() {
        assertThatThrownBy(() -> service.list(PATIENT_ID)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void add_savesTheTrimmedPolicyForThePatient() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));

        InsuranceResponse added = service.add(PATIENT_ID,
                new AddInsuranceRequest("  HDFC ERGO ", " 2805202612345678 ", LocalDate.of(2026, 5, 1)));

        ArgumentCaptor<InsurancePlan> saved = ArgumentCaptor.forClass(InsurancePlan.class);
        verify(planRepository).save(saved.capture());
        assertThat(saved.getValue().getPatient()).isSameAs(patient);
        assertThat(saved.getValue().getInsurerName()).isEqualTo("HDFC ERGO");
        assertThat(saved.getValue().getPolicyNumber()).isEqualTo("2805202612345678");
        assertThat(added).isEqualTo(new InsuranceResponse(7L, "HDFC ERGO", "2805202612345678", LocalDate.of(2026, 5, 1)));
    }

    @Test
    void add_forAnUnknownPatient_isNotFound_andSavesNothing() {
        assertThatThrownBy(() -> service.add(PATIENT_ID,
                new AddInsuranceRequest("HDFC ERGO", "1", LocalDate.of(2026, 5, 1))))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(planRepository, never()).save(any(InsurancePlan.class));
    }

    @Test
    void delete_removesThePatientsOwnPolicy() {
        InsurancePlan plan = starHealth();
        when(planRepository.findByIdAndPatient_PatientId(5L, PATIENT_ID)).thenReturn(Optional.of(plan));

        service.delete(PATIENT_ID, 5L);

        verify(planRepository).delete(plan);
    }

    @Test
    void delete_ofAPolicyThatBelongsToAnotherPatient_isNotFound() {
        // The repository only finds a policy together with its owner, so another patient's id gives nothing.
        when(planRepository.findByIdAndPatient_PatientId(5L, PATIENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(PATIENT_ID, 5L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Insurance policy not found");
        verify(planRepository, never()).delete(any(InsurancePlan.class));
    }

    @Test
    void update_replacesTheThreeFields_andTrimsThem() {
        InsurancePlan plan = starHealth();
        when(planRepository.findByIdAndPatient_PatientId(5L, PATIENT_ID)).thenReturn(Optional.of(plan));

        InsuranceResponse r = service.update(PATIENT_ID, 5L,
                new AddInsuranceRequest("  HDFC ERGO ", " P/1/2 ", LocalDate.of(2026, 5, 1)));

        assertThat(r.insurerName()).isEqualTo("HDFC ERGO");
        assertThat(r.policyNumber()).isEqualTo("P/1/2");
        assertThat(r.effectiveDate()).isEqualTo(LocalDate.of(2026, 5, 1));
        verify(planRepository).save(plan);
    }

    @Test
    void update_aPolicyOfAnotherPatient_isNotFound_andNothingIsSaved() {
        when(planRepository.findByIdAndPatient_PatientId(5L, PATIENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(PATIENT_ID, 5L,
                new AddInsuranceRequest("HDFC ERGO", "P/1/2", LocalDate.of(2026, 5, 1))))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(planRepository, never()).save(any());
    }
}
