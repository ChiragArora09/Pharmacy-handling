package com.chirag.patientservice.service;

import com.chirag.patientservice.dto.request.UpdatePatientRequest;
import com.chirag.patientservice.dto.response.ContactResponse;
import com.chirag.patientservice.dto.response.PatientStatusResponse;
import com.chirag.patientservice.entity.AppUser;
import com.chirag.patientservice.repository.AppUserRepository;
import com.chirag.patientservice.dto.response.PatientLookupResponse;
import com.chirag.patientservice.dto.response.PatientResponse;
import com.chirag.patientservice.dto.response.PreferenceResponse;
import com.chirag.patientservice.entity.NotificationPreference.Channel;
import com.chirag.patientservice.entity.Patient;
import com.chirag.patientservice.exception.ResourceNotFoundException;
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

class PatientServiceTest {

    private static final UUID PATIENT_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PHARMACY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID OTHER_PHARMACY_ID = UUID.fromString("10000000-0000-4000-8000-000000000007");

    private PatientRepository patientRepository;
    private PreferenceService preferenceService;
    private AppUserRepository appUserRepository;
    private PatientService service;

    @BeforeEach
    void setUp() {
        patientRepository = mock(PatientRepository.class);
        preferenceService = mock(PreferenceService.class);
        appUserRepository = mock(AppUserRepository.class);
        service = new PatientService(patientRepository, preferenceService, appUserRepository);
        when(patientRepository.save(any(Patient.class))).thenAnswer(call -> call.getArgument(0));
    }

    private Patient rohan() {
        return Patient.builder()
                .patientId(PATIENT_ID).firstName("Rohan").lastName("Mehta")
                .dateOfBirth(LocalDate.of(1985, 6, 14)).email("rohan.mehta@demo.test")
                .phone("+91 98765 43210").preferredPharmacyId(PHARMACY_ID)
                .build();
    }

    // ------------------------------------------------------------------ profile

    @Test
    void getProfile_returnsTheProfile() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(rohan()));

        PatientResponse profile = service.getProfile(PATIENT_ID);

        assertThat(profile.patientId()).isEqualTo(PATIENT_ID);
        assertThat(profile.firstName()).isEqualTo("Rohan");
        assertThat(profile.email()).isEqualTo("rohan.mehta@demo.test");
        assertThat(profile.dateOfBirth()).isEqualTo(LocalDate.of(1985, 6, 14));
        assertThat(profile.preferredPharmacyId()).isEqualTo(PHARMACY_ID);
    }

    @Test
    void getProfile_ofAnUnknownPatient_isNotFound() {
        assertThatThrownBy(() -> service.getProfile(PATIENT_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Patient not found");
    }

    @Test
    void updateProfile_changesNamePhoneAndPharmacy_butNotEmailOrBirthDate() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(rohan()));

        PatientResponse updated = service.updateProfile(PATIENT_ID,
                new UpdatePatientRequest("  Rohan ", " Mehta-Shah ", " 022 2345 6789 ", OTHER_PHARMACY_ID));

        ArgumentCaptor<Patient> saved = ArgumentCaptor.forClass(Patient.class);
        verify(patientRepository).save(saved.capture());
        assertThat(saved.getValue().getLastName()).isEqualTo("Mehta-Shah");
        assertThat(saved.getValue().getPhone()).isEqualTo("022 2345 6789");
        assertThat(saved.getValue().getPreferredPharmacyId()).isEqualTo(OTHER_PHARMACY_ID);
        assertThat(saved.getValue().getEmail()).isEqualTo("rohan.mehta@demo.test");
        assertThat(saved.getValue().getDateOfBirth()).isEqualTo(LocalDate.of(1985, 6, 14));
        assertThat(updated.firstName()).isEqualTo("Rohan");
    }

    @Test
    void updateProfile_withABlankPhoneAndNoPharmacy_clearsBoth() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(rohan()));

        service.updateProfile(PATIENT_ID, new UpdatePatientRequest("Rohan", "Mehta", "   ", null));

        ArgumentCaptor<Patient> saved = ArgumentCaptor.forClass(Patient.class);
        verify(patientRepository).save(saved.capture());
        assertThat(saved.getValue().getPhone()).isNull();
        assertThat(saved.getValue().getPreferredPharmacyId()).isNull();
    }

    @Test
    void updateProfile_ofAnUnknownPatient_isNotFound_andSavesNothing() {
        assertThatThrownBy(() -> service.updateProfile(PATIENT_ID, new UpdatePatientRequest("A", "B", null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(patientRepository, never()).save(any(Patient.class));
    }

    // ------------------------------------------------------------------ the pharmacy's lookup

    @Test
    void lookupByEmail_findsByTheExactEmail_ignoringCaseAndSpaces() {
        when(patientRepository.findByEmail("rohan.mehta@demo.test")).thenReturn(Optional.of(rohan()));

        PatientLookupResponse found = service.lookupByEmail("  ROHAN.Mehta@Demo.test ");

        assertThat(found.patientId()).isEqualTo(PATIENT_ID);
        assertThat(found.firstName()).isEqualTo("Rohan");
        assertThat(found.lastName()).isEqualTo("Mehta");
    }

    @Test
    void lookupByEmail_withOnlyAPartOfTheEmail_findsNobody() {
        assertThatThrownBy(() -> service.lookupByEmail("rohan"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("No patient found with that email");
        verify(patientRepository).findByEmail("rohan");
    }

    // ------------------------------------------------------------------ for notification-service

    @Test
    void contactFor_givesTheEmailThePhoneAndTheChannels() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(rohan()));
        List<PreferenceResponse> channels = List.of(
                new PreferenceResponse(Channel.EMAIL, true, 2),
                new PreferenceResponse(Channel.SMS, false, 3),
                new PreferenceResponse(Channel.PUSH, false, 3));
        when(preferenceService.list(PATIENT_ID)).thenReturn(channels);

        ContactResponse contact = service.contactFor(PATIENT_ID);

        assertThat(contact.patientId()).isEqualTo(PATIENT_ID);
        assertThat(contact.email()).isEqualTo("rohan.mehta@demo.test");
        assertThat(contact.phone()).isEqualTo("+91 98765 43210");
        assertThat(contact.preferences()).isEqualTo(channels);
    }

    @Test
    void contactFor_anUnknownPatient_isNotFound() {
        assertThatThrownBy(() -> service.contactFor(PATIENT_ID)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ------------------------------------------------------------------ status, for other services

    private AppUser login(boolean active) {
        return AppUser.builder().userId(UUID.randomUUID()).email("rohan.mehta@demo.test").passwordHash("x")
                .role(AppUser.Role.PATIENT).patientId(PATIENT_ID).active(active).build();
    }

    @Test
    void statusOf_aPatientWithAnActiveLogin_isActive() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(rohan()));
        when(appUserRepository.findByPatientId(PATIENT_ID)).thenReturn(Optional.of(login(true)));

        assertThat(service.statusOf(PATIENT_ID)).isEqualTo(new PatientStatusResponse(PATIENT_ID, true));
    }

    @Test
    void statusOf_aSwitchedOffLogin_isNotActive() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(rohan()));
        when(appUserRepository.findByPatientId(PATIENT_ID)).thenReturn(Optional.of(login(false)));

        assertThat(service.statusOf(PATIENT_ID).active()).isFalse();
    }

    @Test
    void statusOf_aPatientRecordWithoutALogin_countsAsActive() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(rohan()));
        when(appUserRepository.findByPatientId(PATIENT_ID)).thenReturn(Optional.empty());

        assertThat(service.statusOf(PATIENT_ID).active()).isTrue();
    }

    @Test
    void statusOf_anUnknownPatient_isNotFound() {
        assertThatThrownBy(() -> service.statusOf(PATIENT_ID)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void contactFor_tellsWhetherTheAccountIsActive() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(rohan()));
        when(preferenceService.list(PATIENT_ID)).thenReturn(List.of());
        when(appUserRepository.findByPatientId(PATIENT_ID)).thenReturn(Optional.of(login(false)));

        assertThat(service.contactFor(PATIENT_ID).active()).isFalse();
    }
}
