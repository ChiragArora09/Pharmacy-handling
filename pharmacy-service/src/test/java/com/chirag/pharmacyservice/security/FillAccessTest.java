package com.chirag.pharmacyservice.security;

import com.chirag.common.security.CurrentUser;
import com.chirag.common.security.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FillAccessTest {

    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PRIYA = UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID NAMMA = UUID.fromString("10000000-0000-4000-8000-000000000007");

    private static CurrentUser patient(UUID id) {
        return new CurrentUser(UUID.randomUUID(), Role.PATIENT, id, null);
    }

    private static CurrentUser pharmacy(UUID id) {
        return new CurrentUser(UUID.randomUUID(), Role.PHARMACY, null, id);
    }

    private static final CurrentUser SERVICE = new CurrentUser(UUID.randomUUID(), Role.SERVICE, null, null);
    private static final CurrentUser ADMIN = new CurrentUser(UUID.randomUUID(), Role.ADMIN, null, null);

    @Test
    void read_isAllowedForTheOwner_theHoldingPharmacy_andTheService() {
        assertThatCode(() -> FillAccess.requireRead(patient(ROHAN), ROHAN, SAI_KRUPA)).doesNotThrowAnyException();
        assertThatCode(() -> FillAccess.requireRead(pharmacy(SAI_KRUPA), ROHAN, SAI_KRUPA)).doesNotThrowAnyException();
        assertThatCode(() -> FillAccess.requireRead(SERVICE, ROHAN, SAI_KRUPA)).doesNotThrowAnyException();
    }

    @Test
    void read_isRefusedForAnotherPatient_anotherPharmacy_andAdmin() {
        assertThatThrownBy(() -> FillAccess.requireRead(patient(PRIYA), ROHAN, SAI_KRUPA)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> FillAccess.requireRead(pharmacy(NAMMA), ROHAN, SAI_KRUPA)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> FillAccess.requireRead(ADMIN, ROHAN, SAI_KRUPA)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void change_isOnlyForThePharmacyThatHoldsTheFill() {
        assertThatCode(() -> FillAccess.requireOwnPharmacy(pharmacy(SAI_KRUPA), SAI_KRUPA)).doesNotThrowAnyException();
        assertThatThrownBy(() -> FillAccess.requireOwnPharmacy(pharmacy(NAMMA), SAI_KRUPA)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> FillAccess.requireOwnPharmacy(patient(ROHAN), SAI_KRUPA)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> FillAccess.requireOwnPharmacy(SERVICE, SAI_KRUPA)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> FillAccess.requireOwnPharmacy(ADMIN, SAI_KRUPA)).isInstanceOf(AccessDeniedException.class);
    }
}
