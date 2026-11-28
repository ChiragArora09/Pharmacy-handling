package com.chirag.common.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Who is calling, read from the token claims. Plain Java: no Spring context is started.
class CurrentUserTest {

    private static final UUID USER_ID = UUID.fromString("30000000-0000-4000-8000-000000000001");
    private static final UUID PATIENT_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID OTHER_PATIENT_ID = UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID PHARMACY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID OTHER_PHARMACY_ID = UUID.fromString("10000000-0000-4000-8000-000000000007");

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    private static Map<String, Object> claims(String role, UUID patientId, UUID pharmacyId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("sub", USER_ID.toString());
        if (role != null) {
            claims.put("role", role);
        }
        if (patientId != null) {
            claims.put("patientId", patientId.toString());
        }
        if (pharmacyId != null) {
            claims.put("pharmacyId", pharmacyId.toString());
        }
        return claims;
    }

    private static CurrentUser patient() {
        return CurrentUser.fromClaims(claims("PATIENT", PATIENT_ID, null));
    }

    private static CurrentUser pharmacy() {
        return CurrentUser.fromClaims(claims("PHARMACY", null, PHARMACY_ID));
    }

    // ------------------------------------------------------------------ reading the claims

    @Test
    void aPatientToken_givesThePatientIdAndNoPharmacy() {
        CurrentUser user = patient();

        assertThat(user.userId()).isEqualTo(USER_ID);
        assertThat(user.role()).isEqualTo(Role.PATIENT);
        assertThat(user.patientId()).isEqualTo(PATIENT_ID);
        assertThat(user.pharmacyId()).isNull();
        assertThat(user.isPatient()).isTrue();
        assertThat(user.isPharmacy()).isFalse();
    }

    @Test
    void aPharmacyToken_givesThePharmacyIdAndNoPatient() {
        CurrentUser user = pharmacy();

        assertThat(user.role()).isEqualTo(Role.PHARMACY);
        assertThat(user.pharmacyId()).isEqualTo(PHARMACY_ID);
        assertThat(user.patientId()).isNull();
        assertThat(user.isPharmacy()).isTrue();
    }

    @Test
    void anAdminAndAServiceNeedNoId() {
        CurrentUser admin = CurrentUser.fromClaims(claims("ADMIN", null, null));
        CurrentUser service = CurrentUser.fromClaims(claims("SERVICE", null, null));

        assertThat(admin.isAdmin()).isTrue();
        assertThat(admin.patientId()).isNull();
        assertThat(admin.pharmacyId()).isNull();
        assertThat(service.isService()).isTrue();
    }

    @Test
    void aPatientTokenWithoutAPatientId_isRefused() {
        assertThatThrownBy(() -> CurrentUser.fromClaims(claims("PATIENT", null, null)))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("not valid");
    }

    @Test
    void aPharmacyTokenWithoutAPharmacyId_isRefused() {
        assertThatThrownBy(() -> CurrentUser.fromClaims(claims("PHARMACY", PATIENT_ID, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void aTokenWithoutARole_isRefused() {
        assertThatThrownBy(() -> CurrentUser.fromClaims(claims(null, PATIENT_ID, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void aTokenWithAnUnknownRole_isRefused() {
        assertThatThrownBy(() -> CurrentUser.fromClaims(claims("DOCTOR", PATIENT_ID, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void aTokenWhoseUserIdIsNotAnId_isRefused() {
        Map<String, Object> claims = claims("PATIENT", PATIENT_ID, null);
        claims.put("sub", "rohan");

        assertThatThrownBy(() -> CurrentUser.fromClaims(claims)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void aTokenWhoseUserIdIsMissing_isRefused() {
        Map<String, Object> claims = claims("PATIENT", PATIENT_ID, null);
        claims.remove("sub");

        assertThatThrownBy(() -> CurrentUser.fromClaims(claims)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void aPatientIdThatIsNotAnId_isRefused() {
        Map<String, Object> claims = claims("PATIENT", null, null);
        claims.put("patientId", "not-an-id");

        assertThatThrownBy(() -> CurrentUser.fromClaims(claims)).isInstanceOf(AccessDeniedException.class);
    }

    // ------------------------------------------------------------------ whose data is it

    @Test
    void aPatientOwnsOnlyTheirOwnPatientId() {
        CurrentUser user = patient();

        assertThat(user.ownsPatient(PATIENT_ID)).isTrue();
        assertThat(user.ownsPatient(OTHER_PATIENT_ID)).isFalse();
        assertThat(user.ownsPatient(null)).isFalse();
    }

    @Test
    void aPharmacyOwnsNoPatient_evenWithTheSameIdValue() {
        CurrentUser user = pharmacy();

        assertThat(user.ownsPatient(PATIENT_ID)).isFalse();
        assertThat(user.ownsPatient(PHARMACY_ID)).isFalse();
    }

    @Test
    void aPharmacyOwnsOnlyItsOwnPharmacyId() {
        CurrentUser user = pharmacy();

        assertThat(user.ownsPharmacy(PHARMACY_ID)).isTrue();
        assertThat(user.ownsPharmacy(OTHER_PHARMACY_ID)).isFalse();
        assertThat(user.ownsPharmacy(null)).isFalse();
    }

    @Test
    void aPatientOwnsNoPharmacy() {
        assertThat(patient().ownsPharmacy(PHARMACY_ID)).isFalse();
    }

    @Test
    void anAdminOwnsNothing() {
        CurrentUser admin = CurrentUser.fromClaims(claims("ADMIN", null, null));

        assertThat(admin.ownsPatient(PATIENT_ID)).isFalse();
        assertThat(admin.ownsPharmacy(PHARMACY_ID)).isFalse();
    }

    @Test
    void requireOwnPatient_passesForTheOwnId() {
        assertThatCode(() -> patient().requireOwnPatient(PATIENT_ID)).doesNotThrowAnyException();
    }

    @Test
    void requireOwnPatient_refusesAnotherPatientsId() {
        assertThatThrownBy(() -> patient().requireOwnPatient(OTHER_PATIENT_ID))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("your own data");
    }

    @Test
    void requireOwnPatient_refusesAPharmacy() {
        assertThatThrownBy(() -> pharmacy().requireOwnPatient(PATIENT_ID))
                .isInstanceOf(AccessDeniedException.class);
    }

    // ------------------------------------------------------------------ the request that is being handled

    @Test
    void current_readsTheLoginOfTheRequest() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claims(map -> map.putAll(claims("PHARMACY", null, PHARMACY_ID)))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        CurrentUser user = CurrentUser.current();

        assertThat(user.role()).isEqualTo(Role.PHARMACY);
        assertThat(user.pharmacyId()).isEqualTo(PHARMACY_ID);
    }

    @Test
    void current_withNoLogin_isRefused() {
        assertThatThrownBy(CurrentUser::current)
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }
}
