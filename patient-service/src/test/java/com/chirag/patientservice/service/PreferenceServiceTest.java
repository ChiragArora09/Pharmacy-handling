package com.chirag.patientservice.service;

import com.chirag.patientservice.dto.request.UpdatePreferenceRequest;
import com.chirag.patientservice.dto.response.PreferenceResponse;
import com.chirag.patientservice.entity.NotificationPreference;
import com.chirag.patientservice.entity.NotificationPreference.Channel;
import com.chirag.patientservice.entity.Patient;
import com.chirag.patientservice.exception.ResourceNotFoundException;
import com.chirag.patientservice.repository.NotificationPreferenceRepository;
import com.chirag.patientservice.repository.PatientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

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

class PreferenceServiceTest {

    private static final UUID PATIENT_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");

    private PatientRepository patientRepository;
    private NotificationPreferenceRepository preferenceRepository;
    private PreferenceService service;
    private Patient patient;

    @BeforeEach
    void setUp() {
        patientRepository = mock(PatientRepository.class);
        preferenceRepository = mock(NotificationPreferenceRepository.class);
        service = new PreferenceService(patientRepository, preferenceRepository);
        patient = Patient.builder().patientId(PATIENT_ID).firstName("Rohan").lastName("Mehta").build();
        when(preferenceRepository.save(any(NotificationPreference.class))).thenAnswer(call -> call.getArgument(0));
    }

    private NotificationPreference saved(Channel channel, boolean enabled, int days) {
        return NotificationPreference.builder().id(1L).patient(patient).channel(channel)
                .enabled(enabled).reminderDaysBefore(days).build();
    }

    // ------------------------------------------------------------------ list

    @Test
    void list_ofAPatientWithNothingSaved_showsAllThreeChannelsSwitchedOff() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(preferenceRepository.findByPatient_PatientId(PATIENT_ID)).thenReturn(List.of());

        List<PreferenceResponse> list = service.list(PATIENT_ID);

        assertThat(list).extracting(PreferenceResponse::channel)
                .containsExactly(Channel.EMAIL, Channel.SMS, Channel.PUSH);
        assertThat(list).allSatisfy(p -> {
            assertThat(p.enabled()).isFalse();
            assertThat(p.reminderDaysBefore()).isEqualTo(3);
        });
    }

    @Test
    void list_showsTheSavedChannels_andTheDefaultForTheRest_inAFixedOrder() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        // Saved in a different order on purpose.
        when(preferenceRepository.findByPatient_PatientId(PATIENT_ID))
                .thenReturn(List.of(saved(Channel.PUSH, true, 5), saved(Channel.EMAIL, true, 2)));

        List<PreferenceResponse> list = service.list(PATIENT_ID);

        assertThat(list).containsExactly(
                new PreferenceResponse(Channel.EMAIL, true, 2),
                new PreferenceResponse(Channel.SMS, false, 3),
                new PreferenceResponse(Channel.PUSH, true, 5));
    }

    @Test
    void list_ofAnUnknownPatient_isNotFound() {
        assertThatThrownBy(() -> service.list(PATIENT_ID)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ------------------------------------------------------------------ update

    @Test
    void update_createsTheChannelTheFirstTime() {
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(preferenceRepository.findByPatient_PatientIdAndChannel(PATIENT_ID, Channel.SMS)).thenReturn(Optional.empty());

        PreferenceResponse response = service.update(PATIENT_ID, Channel.SMS, new UpdatePreferenceRequest(true, 2));

        ArgumentCaptor<NotificationPreference> savedRow = ArgumentCaptor.forClass(NotificationPreference.class);
        verify(preferenceRepository).save(savedRow.capture());
        assertThat(savedRow.getValue().getPatient()).isSameAs(patient);
        assertThat(savedRow.getValue().getChannel()).isEqualTo(Channel.SMS);
        assertThat(savedRow.getValue().isEnabled()).isTrue();
        assertThat(savedRow.getValue().getReminderDaysBefore()).isEqualTo(2);
        assertThat(response).isEqualTo(new PreferenceResponse(Channel.SMS, true, 2));
    }

    @Test
    void update_changesTheExistingChannel() {
        NotificationPreference existing = saved(Channel.EMAIL, true, 3);
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(preferenceRepository.findByPatient_PatientIdAndChannel(PATIENT_ID, Channel.EMAIL))
                .thenReturn(Optional.of(existing));

        PreferenceResponse response = service.update(PATIENT_ID, Channel.EMAIL, new UpdatePreferenceRequest(false, 7));

        assertThat(existing.isEnabled()).isFalse();
        assertThat(existing.getReminderDaysBefore()).isEqualTo(7);
        assertThat(response).isEqualTo(new PreferenceResponse(Channel.EMAIL, false, 7));
    }

    @Test
    void update_ofAnUnknownPatient_isNotFound_andSavesNothing() {
        assertThatThrownBy(() -> service.update(PATIENT_ID, Channel.SMS, new UpdatePreferenceRequest(true, 2)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(preferenceRepository, never()).save(any(NotificationPreference.class));
    }

    // ------------------------------------------------------------------ disable all

    @Test
    void disableAll_switchesOffTheChannelsThatAreOn_andLeavesTheOthersAlone() {
        NotificationPreference email = saved(Channel.EMAIL, true, 2);
        NotificationPreference sms = saved(Channel.SMS, false, 3);
        when(patientRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(preferenceRepository.findByPatient_PatientId(PATIENT_ID)).thenReturn(List.of(email, sms));

        service.disableAll(PATIENT_ID);

        assertThat(email.isEnabled()).isFalse();
        assertThat(email.getReminderDaysBefore()).isEqualTo(2);
        verify(preferenceRepository).save(email);
        verify(preferenceRepository, never()).save(sms);
    }
}
