package com.chirag.patientservice.mapper;

import com.chirag.patientservice.dto.response.InsuranceResponse;
import com.chirag.patientservice.dto.response.PatientLookupResponse;
import com.chirag.patientservice.dto.response.PatientResponse;
import com.chirag.patientservice.dto.response.PreferenceResponse;
import com.chirag.patientservice.entity.InsurancePlan;
import com.chirag.patientservice.entity.NotificationPreference;
import com.chirag.patientservice.entity.Patient;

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
