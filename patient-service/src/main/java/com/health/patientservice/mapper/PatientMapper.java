package com.health.patientservice.mapper;

import com.health.patientservice.dto.response.InsuranceResponse;
import com.health.patientservice.dto.response.PatientLookupResponse;
import com.health.patientservice.dto.response.PatientResponse;
import com.health.patientservice.dto.response.PreferenceResponse;
import com.health.patientservice.entity.InsurancePlan;
import com.health.patientservice.entity.NotificationPreference;
import com.health.patientservice.entity.Patient;

public final class PatientMapper {

    private PatientMapper() {
    }

    public static PatientResponse toPatientResponse(Patient patient) {
        return new PatientResponse(
                patient.getPatientId(),
                patient.getFirstName(),
                patient.getLastName(),
                patient.getDateOfBirth(),
                patient.getEmail(),
                patient.getPhone(),
                patient.getPreferredPharmacyId());
    }

    public static PatientLookupResponse toLookupResponse(Patient patient) {
        return new PatientLookupResponse(patient.getPatientId(), patient.getFirstName(), patient.getLastName());
    }

    public static PreferenceResponse toPreferenceResponse(NotificationPreference preference) {
        return new PreferenceResponse(
                preference.getChannel(),
                preference.isEnabled(),
                preference.getReminderDaysBefore());
    }

    public static InsuranceResponse toInsuranceResponse(InsurancePlan plan) {
        return new InsuranceResponse(
                plan.getId(),
                plan.getInsurerName(),
                plan.getPolicyNumber(),
                plan.getEffectiveDate());
    }
}
