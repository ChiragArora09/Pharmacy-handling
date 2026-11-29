package com.chirag.prescriptionservice.security;

import com.chirag.common.security.CurrentUser;
import com.chirag.common.security.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Who may read one renewal request. Plain Java.
class RenewalAccessTest {

    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PRIYA = UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID NAMMA = UUID.fromString("10000000-0000-4000-8000-000000000007");

    private static CurrentUser user(Role role, UUID patientId, UUID pharmacyId) {
        return new CurrentUser(UUID.randomUUID(), role, patientId, pharmacyId);
    }

    @Test
    void theOwnPatientAndTheHomePharmacyMayRead() {
        assertThatCode(() -> RenewalAccess.requireRead(user(Role.PATIENT, ROHAN, null), ROHAN, SAI_KRUPA)).doesNotThrowAnyException();
        assertThatCode(() -> RenewalAccess.requireRead(user(Role.PHARMACY, null, SAI_KRUPA), ROHAN, SAI_KRUPA)).doesNotThrowAnyException();
    }

    @Test
    void anotherPatientOrPharmacyMayNot() {
        assertThatThrownBy(() -> RenewalAccess.requireRead(user(Role.PATIENT, PRIYA, null), ROHAN, SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> RenewalAccess.requireRead(user(Role.PHARMACY, null, NAMMA), ROHAN, SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void adminAndServicesMayNot() {
        assertThatThrownBy(() -> RenewalAccess.requireRead(user(Role.ADMIN, null, null), ROHAN, SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> RenewalAccess.requireRead(user(Role.SERVICE, null, null), ROHAN, SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class);
    }
}
