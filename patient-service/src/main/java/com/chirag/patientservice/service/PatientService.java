package com.chirag.patientservice.service;

import com.chirag.patientservice.dto.request.UpdatePatientRequest;
import com.chirag.patientservice.dto.response.ContactResponse;
import com.chirag.patientservice.dto.response.PatientLookupResponse;
import com.chirag.patientservice.dto.response.PatientResponse;
import com.chirag.patientservice.entity.Patient;
import com.chirag.patientservice.exception.ResourceNotFoundException;
import com.chirag.patientservice.mapper.PatientMapper;
import com.chirag.patientservice.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

// Profile, the pharmacy's lookup by email, and the contact details notification-service asks for.
// Who may call each of these is decided in the controllers, from the login token.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PatientService {

    private final PatientRepository patientRepository;
    private final PreferenceService preferenceService;

    public PatientResponse getProfile(UUID patientId) {
        return PatientMapper.toPatientResponse(findPatient(patientId));
    }

    @Transactional
    public PatientResponse updateProfile(UUID patientId, UpdatePatientRequest request) {
        Patient patient = findPatient(patientId);
        patient.setFirstName(request.firstName().trim());
        patient.setLastName(request.lastName().trim());
        patient.setPhone(request.phone() == null || request.phone().isBlank() ? null : request.phone().trim());
        patient.setPreferredPharmacyId(request.preferredPharmacyId());
        return PatientMapper.toPatientResponse(patientRepository.save(patient));
    }

    // Exact match only. A part of an email finds nothing, so nobody can browse the patient list.
    public PatientLookupResponse lookupByEmail(String email) {
        return patientRepository.findByEmail(Emails.normalize(email))
                .map(PatientMapper::toLookupResponse)
                .orElseThrow(() -> new ResourceNotFoundException("No patient found with that email"));
    }

    public ContactResponse contactFor(UUID patientId) {
        Patient patient = findPatient(patientId);
        return new ContactResponse(
                patient.getPatientId(),
                patient.getFirstName(),
                patient.getLastName(),
                patient.getEmail(),
                patient.getPhone(),
                preferenceService.list(patientId));
    }

    private Patient findPatient(UUID patientId) {
        return patientRepository.findById(patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Patient not found: " + patientId));
    }
}
