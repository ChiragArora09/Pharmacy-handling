package com.chirag.prescriptionservice.security;

import com.chirag.common.security.CurrentUser;
import com.chirag.common.security.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Whose prescription is it? Plain Java: no Spring context is started.
class PrescriptionAccessTest {

    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PRIYA = UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID NAMMA = UUID.fromString("10000000-0000-4000-8000-000000000007");

    // The prescription in these tests belongs to ROHAN and is held at SAI_KRUPA.

    private static CurrentUser patient(UUID patientId) {
        return new CurrentUser(UUID.randomUUID(), Role.PATIENT, patientId, null);
    }

    private static CurrentUser pharmacy(UUID pharmacyId) {
        return new CurrentUser(UUID.randomUUID(), Role.PHARMACY, null, pharmacyId);
    }

    private static CurrentUser admin() {
        return new CurrentUser(UUID.randomUUID(), Role.ADMIN, null, null);
    }

    private static CurrentUser service() {
        return new CurrentUser(UUID.randomUUID(), Role.SERVICE, null, null);
    }

    // ------------------------------------------------------------------ read

    @Test
    void read_isAllowedForThePatientItBelongsTo() {
        assertThatCode(() -> PrescriptionAccess.requireRead(patient(ROHAN), ROHAN, SAI_KRUPA)).doesNotThrowAnyException();
    }

    @Test
    void read_isAllowedForThePharmacyThatHoldsIt() {
        assertThatCode(() -> PrescriptionAccess.requireRead(pharmacy(SAI_KRUPA), ROHAN, SAI_KRUPA)).doesNotThrowAnyException();
    }

    @Test
    void read_isAllowedForAnotherService() {
        assertThatCode(() -> PrescriptionAccess.requireRead(service(), ROHAN, SAI_KRUPA)).doesNotThrowAnyException();
    }

    @Test
    void read_isRefusedForAnotherPatient() {
        assertThatThrownBy(() -> PrescriptionAccess.requireRead(patient(PRIYA), ROHAN, SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("your own prescriptions");
    }

    @Test
    void read_isRefusedForAnotherPharmacy() {
        assertThatThrownBy(() -> PrescriptionAccess.requireRead(pharmacy(NAMMA), ROHAN, SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void read_isRefusedForAnAdmin_whoOnlyRunsTheOperatorEndpoints() {
        assertThatThrownBy(() -> PrescriptionAccess.requireRead(admin(), ROHAN, SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class);
    }

    // ------------------------------------------------------------------ fill

    @Test
    void fill_isAllowedForThePharmacyThatHoldsIt_andForAnotherService() {
        assertThatCode(() -> PrescriptionAccess.requireFill(pharmacy(SAI_KRUPA), SAI_KRUPA)).doesNotThrowAnyException();
        assertThatCode(() -> PrescriptionAccess.requireFill(service(), SAI_KRUPA)).doesNotThrowAnyException();
    }

    @Test
    void fill_isRefusedForAnotherPharmacy() {
        assertThatThrownBy(() -> PrescriptionAccess.requireFill(pharmacy(NAMMA), SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("pharmacy that holds");
    }

    @Test
    void fill_isRefusedForAPatient_evenTheOwner() {
        assertThatThrownBy(() -> PrescriptionAccess.requireFill(patient(ROHAN), SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void fill_isRefusedForAnAdmin() {
        assertThatThrownBy(() -> PrescriptionAccess.requireFill(admin(), SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class);
    }

    // ------------------------------------------------------------------ cancel

    @Test
    void cancel_isAllowedForThePatientItBelongsTo_andForThePharmacyThatHoldsIt() {
        assertThatCode(() -> PrescriptionAccess.requireCancel(patient(ROHAN), ROHAN, SAI_KRUPA)).doesNotThrowAnyException();
        assertThatCode(() -> PrescriptionAccess.requireCancel(pharmacy(SAI_KRUPA), ROHAN, SAI_KRUPA)).doesNotThrowAnyException();
    }

    @Test
    void cancel_isRefusedForAnotherPatient_andForAnotherPharmacy() {
        assertThatThrownBy(() -> PrescriptionAccess.requireCancel(patient(PRIYA), ROHAN, SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("your own prescriptions");
        assertThatThrownBy(() -> PrescriptionAccess.requireCancel(pharmacy(NAMMA), ROHAN, SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void cancel_isRefusedForAServiceAndForAnAdmin() {
        assertThatThrownBy(() -> PrescriptionAccess.requireCancel(service(), ROHAN, SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> PrescriptionAccess.requireCancel(admin(), ROHAN, SAI_KRUPA))
                .isInstanceOf(AccessDeniedException.class);
    }
}
