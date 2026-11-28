package com.chirag.prescriptionservice.mapper;

import com.chirag.prescriptionservice.dto.response.DuePrescriptionResponse;
import com.chirag.prescriptionservice.dto.response.DueReason;
import com.chirag.prescriptionservice.dto.response.MedicationResponse;
import com.chirag.prescriptionservice.dto.response.PrescriberResponse;
import com.chirag.prescriptionservice.dto.response.PrescriptionResponse;
import com.chirag.prescriptionservice.entity.Medication;
import com.chirag.prescriptionservice.entity.Prescriber;
import com.chirag.prescriptionservice.entity.Prescription;

// Turns entities into API responses. Plain static methods: nothing here needs Spring.
public final class PrescriptionMapper {

    private PrescriptionMapper() {
    }

    public static MedicationResponse toResponse(Medication medication) {
        return new MedicationResponse(
                medication.getMedicationId(),
                medication.getProductCode(),
                medication.getName(),
                medication.getGenericName(),
                medication.getStrength(),
                medication.getForm(),
                medication.isControlled(),
                medication.getDrugKey());
    }

    public static PrescriberResponse toResponse(Prescriber prescriber) {
        return new PrescriberResponse(
                prescriber.getPrescriberId(),
                prescriber.getRegistrationNumber(),
                prescriber.getFirstName(),
                prescriber.getLastName(),
                prescriber.getPhone());
    }

    public static PrescriptionResponse toResponse(Prescription prescription) {
        return new PrescriptionResponse(
                prescription.getPrescriptionId(),
                prescription.getPatientId(),
                prescription.getPharmacyId(),
                toResponse(prescription.getMedication()),
                toResponse(prescription.getPrescriber()),
                prescription.getRxNumber(),
                prescription.getQuantityPrescribed(),
                prescription.getDaysSupply(),
                prescription.getRefillsAuthorized(),
                prescription.getRefillsRemaining(),
                prescription.getLastFilledDate(),
                prescription.getNextRefillDueDate(),
                prescription.getRefillRequestedAt(),
                prescription.getStatus(),
                prescription.getWrittenDate(),
                prescription.getExpirationDate());
    }

    public static DuePrescriptionResponse toDueResponse(Prescription prescription, DueReason reason) {
        return new DuePrescriptionResponse(
                prescription.getPrescriptionId(),
                prescription.getPatientId(),
                prescription.getPharmacyId(),
                prescription.getRxNumber(),
                toResponse(prescription.getMedication()),
                prescription.getNextRefillDueDate(),
                prescription.getRefillsRemaining(),
                reason);
    }
}
