package com.chirag.pharmacyservice.security;

import com.chirag.common.security.CurrentUser;
import org.springframework.security.access.AccessDeniedException;

import java.util.UUID;

// Who may see or change which fill. The controllers' @PreAuthorize says which kinds of login may call an
// endpoint; these checks say whose data it may be. Not allowed means AccessDeniedException, which
// Spring Security answers with 403.
//
//   read    PATIENT (own fill), PHARMACY (a fill at its own pharmacy), SERVICE.
//   change  PHARMACY (a fill at its own pharmacy) only.
//
// ADMIN is not a reader of patient data.
public final class FillAccess {

    private static final String DENIED = "You are not allowed to see or change this fill.";

    private FillAccess() {
    }

    public static void requireRead(CurrentUser user, UUID patientId, UUID pharmacyId) {
        boolean allowed = user.isService()
                || (user.isPatient() && user.ownsPatient(patientId))
                || (user.isPharmacy() && user.ownsPharmacy(pharmacyId));
        if (!allowed) {
            throw new AccessDeniedException(DENIED);
        }
    }

    public static void requireOwnPharmacy(CurrentUser user, UUID pharmacyId) {
        if (!(user.isPharmacy() && user.ownsPharmacy(pharmacyId))) {
            throw new AccessDeniedException(DENIED);
        }
    }
}
