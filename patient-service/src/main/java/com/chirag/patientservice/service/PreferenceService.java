package com.chirag.patientservice.service;

import com.chirag.patientservice.dto.request.UpdatePreferenceRequest;
import com.chirag.patientservice.dto.response.PreferenceResponse;
import com.chirag.patientservice.entity.NotificationPreference;
import com.chirag.patientservice.entity.NotificationPreference.Channel;
import com.chirag.patientservice.entity.Patient;
import com.chirag.patientservice.exception.ResourceNotFoundException;
import com.chirag.patientservice.mapper.PatientMapper;
import com.chirag.patientservice.repository.NotificationPreferenceRepository;
import com.chirag.patientservice.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

// Which channels a patient wants reminders on, and how many days before the refill is due (1 to 7).
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PreferenceService {

    public static final int DEFAULT_REMINDER_DAYS = 3;

    private final PatientRepository patientRepository;
    private final NotificationPreferenceRepository preferenceRepository;

    // Always all three channels, in the order EMAIL, SMS, PUSH. A channel the patient never set shows as
    // switched off with 3 days.
    public List<PreferenceResponse> list(UUID patientId) {
        requirePatient(patientId);
        Map<Channel, NotificationPreference> saved = preferenceRepository.findByPatient_PatientId(patientId).stream()
                .collect(Collectors.toMap(NotificationPreference::getChannel, Function.identity()));
        return Arrays.stream(Channel.values())
                .map(channel -> saved.containsKey(channel)
                        ? PatientMapper.toPreferenceResponse(saved.get(channel))
                        : new PreferenceResponse(channel, false, DEFAULT_REMINDER_DAYS))
                .toList();
    }

    // Creates the channel's row the first time, changes it after that.
    @Transactional
    public PreferenceResponse update(UUID patientId, Channel channel, UpdatePreferenceRequest request) {
        Patient patient = requirePatient(patientId);
        NotificationPreference preference = preferenceRepository
                .findByPatient_PatientIdAndChannel(patientId, channel)
                .orElseGet(() -> NotificationPreference.builder().patient(patient).channel(channel).build());
        preference.setEnabled(request.enabled());
        preference.setReminderDaysBefore(request.reminderDaysBefore());
        return PatientMapper.toPreferenceResponse(preferenceRepository.save(preference));
    }

    // Switches every saved channel off. Used when a patient deactivates the account.
    @Transactional
    public void disableAll(UUID patientId) {
        requirePatient(patientId);
        for (NotificationPreference preference : preferenceRepository.findByPatient_PatientId(patientId)) {
            if (preference.isEnabled()) {
                preference.setEnabled(false);
                preferenceRepository.save(preference);
            }
        }
    }

    private Patient requirePatient(UUID patientId) {
        return patientRepository.findById(patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Patient not found: " + patientId));
    }
}
