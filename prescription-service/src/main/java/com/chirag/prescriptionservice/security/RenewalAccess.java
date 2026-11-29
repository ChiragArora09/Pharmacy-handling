package com.chirag.prescriptionservice.security;

import com.chirag.common.security.CurrentUser;
import org.springframework.security.access.AccessDeniedException;

import java.util.UUID;

// Who may use ONE renewal request: the patient it belongs to, or the pharmacy that holds the prescription.
// The patient and the pharmacy come from the login token, never from the request. ADMIN and other services
// do not read renewal requests.
public final class RenewalAccess {

    private RenewalAccess() {
    }

    public static void requireRead(CurrentUser user, UUID patientId, UUID pharmacyId) {
        if (user.ownsPatient(patientId) || user.ownsPharmacy(pharmacyId)) {
            return;
        }
        throw new AccessDeniedException("You can only use your own renewal requests");
    }
}
