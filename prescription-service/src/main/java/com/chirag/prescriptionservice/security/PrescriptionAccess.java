package com.chirag.prescriptionservice.security;

import com.chirag.common.security.CurrentUser;
import org.springframework.security.access.AccessDeniedException;

import java.util.UUID;

// Who may use ONE prescription.
//
// The @PreAuthorize on each endpoint says which kinds of login may call it at all.
// These checks say whether this login may use THIS prescription:
//
//   a patient   only a prescription that belongs to them
//   a pharmacy  only a prescription held at their own pharmacy
//   a service   (pharmacy-service, the reminder service) any prescription it is asked about
//
// The patient and the pharmacy come from the login token, never from the request.
public final class PrescriptionAccess {

    private PrescriptionAccess() {
    }

    // Reading a prescription, or asking whether it can be filled.
    public static void requireRead(CurrentUser user, UUID patientId, UUID pharmacyId) {
        if (user.ownsPatient(patientId) || user.ownsPharmacy(pharmacyId) || user.isService()) {
            return;
        }
        throw new AccessDeniedException("You can only use your own prescriptions");
    }

    // Recording a fill: the pharmacy that holds the prescription, or another service. Never a patient.
    public static void requireFill(CurrentUser user, UUID pharmacyId) {
        if (user.ownsPharmacy(pharmacyId) || user.isService()) {
            return;
        }
        throw new AccessDeniedException("Only the pharmacy that holds this prescription can record a fill");
    }

    // Cancelling: the patient it belongs to, or the pharmacy that holds it.
    public static void requireCancel(CurrentUser user, UUID patientId, UUID pharmacyId) {
        if (user.ownsPatient(patientId) || user.ownsPharmacy(pharmacyId)) {
            return;
        }
        throw new AccessDeniedException("You can only cancel your own prescriptions");
    }
}
