package com.chirag.patientservice.service;

import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.Role;
import com.chirag.patientservice.dto.request.ChangePasswordRequest;
import com.chirag.patientservice.dto.request.LoginRequest;
import com.chirag.patientservice.dto.request.RegisterRequest;
import com.chirag.patientservice.dto.response.LoginResponse;
import com.chirag.patientservice.dto.response.PatientResponse;
import com.chirag.patientservice.entity.AppUser;
import com.chirag.patientservice.entity.NotificationPreference;
import com.chirag.patientservice.entity.Patient;
import com.chirag.patientservice.exception.BusinessRuleViolationException;
import com.chirag.patientservice.exception.ConflictException;
import com.chirag.patientservice.exception.InvalidCredentialsException;
import com.chirag.patientservice.repository.AppUserRepository;
import com.chirag.patientservice.repository.NotificationPreferenceRepository;
import com.chirag.patientservice.repository.PatientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Register and log in. The repositories and the token maker are mocks; the password check is real BCrypt
// (strength 4 here, so the tests stay fast).
class AuthServiceTest {

    private static final UUID USER_ID = UUID.fromString("30000000-0000-4000-8000-000000000001");
    private static final UUID PATIENT_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PHARMACY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");

    // Made once with a plain encoder. It must not be made through the spy inside a when(...) line,
    // because Mockito would then think the stubbing is unfinished.
    private static final String DEMO_HASH = new BCryptPasswordEncoder(4).encode("Demo@12345");

    private PatientRepository patientRepository;
    private AppUserRepository appUserRepository;
    private NotificationPreferenceRepository preferenceRepository;
    private PasswordEncoder encoder;
    private JwtIssuer jwtIssuer;
    private AuthService service;

    @BeforeEach
    void setUp() {
        patientRepository = mock(PatientRepository.class);
        appUserRepository = mock(AppUserRepository.class);
        preferenceRepository = mock(NotificationPreferenceRepository.class);
        encoder = spy(new BCryptPasswordEncoder(4));
        jwtIssuer = mock(JwtIssuer.class);
        service = new AuthService(patientRepository, appUserRepository, preferenceRepository, encoder, jwtIssuer, 60);

        // Like the real repositories, save returns what it was given. The patient gets its id the way the database would.
        when(patientRepository.save(any(Patient.class))).thenAnswer(call -> {
            Patient saved = call.getArgument(0);
            saved.setPatientId(PATIENT_ID);
            return saved;
        });
        when(appUserRepository.save(any(AppUser.class))).thenAnswer(call -> call.getArgument(0));
        when(preferenceRepository.save(any(NotificationPreference.class))).thenAnswer(call -> call.getArgument(0));
    }

    // ------------------------------------------------------------------ register

    private RegisterRequest priya() {
        return new RegisterRequest("  Priya ", "Nair", LocalDate.of(1994, 3, 12),
                "  Priya.Nair@Demo.test ", "   ", "Priya@12345");
    }

    @Test
    void register_createsThePatient_theLogin_andTheDefaultChannel() {
        PatientResponse response = service.register(priya());

        ArgumentCaptor<Patient> patient = ArgumentCaptor.forClass(Patient.class);
        verify(patientRepository).save(patient.capture());
        assertThat(patient.getValue().getFirstName()).isEqualTo("Priya");
        assertThat(patient.getValue().getLastName()).isEqualTo("Nair");
        assertThat(patient.getValue().getEmail()).isEqualTo("priya.nair@demo.test");
        assertThat(patient.getValue().getPhone()).isNull();

        ArgumentCaptor<AppUser> user = ArgumentCaptor.forClass(AppUser.class);
        verify(appUserRepository).save(user.capture());
        assertThat(user.getValue().getEmail()).isEqualTo("priya.nair@demo.test");
        assertThat(user.getValue().getRole()).isEqualTo(AppUser.Role.PATIENT);
        assertThat(user.getValue().getPatientId()).isEqualTo(PATIENT_ID);
        assertThat(user.getValue().getPharmacyId()).isNull();
        assertThat(user.getValue().isActive()).isTrue();

        ArgumentCaptor<NotificationPreference> preference = ArgumentCaptor.forClass(NotificationPreference.class);
        verify(preferenceRepository).save(preference.capture());
        assertThat(preference.getValue().getChannel()).isEqualTo(NotificationPreference.Channel.EMAIL);
        assertThat(preference.getValue().isEnabled()).isTrue();
        assertThat(preference.getValue().getReminderDaysBefore()).isEqualTo(3);
        assertThat(preference.getValue().getPatient().getPatientId()).isEqualTo(PATIENT_ID);

        assertThat(response.patientId()).isEqualTo(PATIENT_ID);
        assertThat(response.email()).isEqualTo("priya.nair@demo.test");
    }

    @Test
    void register_storesABCryptHash_neverThePassword() {
        service.register(priya());

        ArgumentCaptor<AppUser> user = ArgumentCaptor.forClass(AppUser.class);
        verify(appUserRepository).save(user.capture());
        String hash = user.getValue().getPasswordHash();
        assertThat(hash).isNotEqualTo("Priya@12345").startsWith("$2");
        assertThat(encoder.matches("Priya@12345", hash)).isTrue();
        assertThat(encoder.matches("Priya@12346", hash)).isFalse();
    }

    @Test
    void register_keepsAPhoneNumber_whenOneIsGiven() {
        service.register(new RegisterRequest("Priya", "Nair", LocalDate.of(1994, 3, 12),
                "priya.nair@demo.test", " +91 98765 43210 ", "Priya@12345"));

        ArgumentCaptor<Patient> patient = ArgumentCaptor.forClass(Patient.class);
        verify(patientRepository).save(patient.capture());
        assertThat(patient.getValue().getPhone()).isEqualTo("+91 98765 43210");
    }

    @Test
    void register_withAnEmailThatIsAlreadyAPatient_isAConflict() {
        when(patientRepository.existsByEmail("priya.nair@demo.test")).thenReturn(true);

        assertThatThrownBy(() -> service.register(priya()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
        verify(patientRepository, never()).save(any(Patient.class));
        verify(appUserRepository, never()).save(any(AppUser.class));
    }

    @Test
    void register_withAnEmailThatIsAlreadyALogin_isAConflict() {
        when(appUserRepository.existsByEmail("priya.nair@demo.test")).thenReturn(true);

        assertThatThrownBy(() -> service.register(priya())).isInstanceOf(ConflictException.class);
        verify(patientRepository, never()).save(any(Patient.class));
    }

    @Test
    void register_withAPasswordOver72Bytes_isRejected() {
        RegisterRequest tooLong = new RegisterRequest("Priya", "Nair", LocalDate.of(1994, 3, 12),
                "priya.nair@demo.test", null, "a".repeat(73));

        assertThatThrownBy(() -> service.register(tooLong))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("72 bytes");
        verify(patientRepository, never()).save(any(Patient.class));
    }

    @Test
    void register_countsBytes_notCharacters() {
        // 40 rupee signs are only 40 characters but 120 bytes, and BCrypt would silently cut them at 72.
        RegisterRequest tooLong = new RegisterRequest("Priya", "Nair", LocalDate.of(1994, 3, 12),
                "priya.nair@demo.test", null, "₹".repeat(40));

        assertThatThrownBy(() -> service.register(tooLong)).isInstanceOf(BusinessRuleViolationException.class);
    }

    // ------------------------------------------------------------------ login

    private AppUser storedUser(AppUser.Role role, UUID patientId, UUID pharmacyId, boolean active) {
        return AppUser.builder()
                .userId(USER_ID).email("rohan.mehta@demo.test")
                .passwordHash(DEMO_HASH)
                .role(role).patientId(patientId).pharmacyId(pharmacyId).active(active)
                .build();
    }

    @Test
    void login_asAPatient_givesATokenWithThePatientId() {
        when(appUserRepository.findByEmail("rohan.mehta@demo.test"))
                .thenReturn(Optional.of(storedUser(AppUser.Role.PATIENT, PATIENT_ID, null, true)));
        when(jwtIssuer.issue(USER_ID, Role.PATIENT, PATIENT_ID, null, Duration.ofMinutes(60)))
                .thenReturn(new JwtIssuer.IssuedToken("the.token.value", Instant.parse("2026-11-26T10:00:00Z")));

        LoginResponse response = service.login(new LoginRequest("  Rohan.Mehta@Demo.test", "Demo@12345"));

        assertThat(response.accessToken()).isEqualTo("the.token.value");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresInSeconds()).isEqualTo(3600);
        assertThat(response.userId()).isEqualTo(USER_ID);
        assertThat(response.role()).isEqualTo(Role.PATIENT);
        assertThat(response.patientId()).isEqualTo(PATIENT_ID);
        assertThat(response.pharmacyId()).isNull();
    }

    @Test
    void login_asAPharmacy_givesATokenWithThePharmacyId() {
        when(appUserRepository.findByEmail("rohan.mehta@demo.test"))
                .thenReturn(Optional.of(storedUser(AppUser.Role.PHARMACY, null, PHARMACY_ID, true)));
        when(jwtIssuer.issue(USER_ID, Role.PHARMACY, null, PHARMACY_ID, Duration.ofMinutes(60)))
                .thenReturn(new JwtIssuer.IssuedToken("pharmacy.token", Instant.parse("2026-11-26T10:00:00Z")));

        LoginResponse response = service.login(new LoginRequest("rohan.mehta@demo.test", "Demo@12345"));

        assertThat(response.role()).isEqualTo(Role.PHARMACY);
        assertThat(response.pharmacyId()).isEqualTo(PHARMACY_ID);
        assertThat(response.patientId()).isNull();
    }

    @Test
    void login_asAnAdmin_givesATokenWithNoIds() {
        when(appUserRepository.findByEmail("rohan.mehta@demo.test"))
                .thenReturn(Optional.of(storedUser(AppUser.Role.ADMIN, null, null, true)));
        when(jwtIssuer.issue(USER_ID, Role.ADMIN, null, null, Duration.ofMinutes(60)))
                .thenReturn(new JwtIssuer.IssuedToken("admin.token", Instant.parse("2026-11-26T10:00:00Z")));

        LoginResponse response = service.login(new LoginRequest("rohan.mehta@demo.test", "Demo@12345"));

        assertThat(response.role()).isEqualTo(Role.ADMIN);
        assertThat(response.patientId()).isNull();
        assertThat(response.pharmacyId()).isNull();
    }

    @Test
    void login_withAWrongPassword_isRefused_andNoTokenIsMade() {
        when(appUserRepository.findByEmail("rohan.mehta@demo.test"))
                .thenReturn(Optional.of(storedUser(AppUser.Role.PATIENT, PATIENT_ID, null, true)));

        assertThatThrownBy(() -> service.login(new LoginRequest("rohan.mehta@demo.test", "Wrong@12345")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");
        verify(jwtIssuer, never()).issue(any(), any(), any(), any(), any());
    }

    @Test
    void login_withAnUnknownEmail_isRefusedWithTheSameMessage() {
        when(appUserRepository.findByEmail("nobody@demo.test")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("nobody@demo.test", "Demo@12345")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");
        verify(jwtIssuer, never()).issue(any(), any(), any(), any(), any());
    }

    @Test
    void login_withAnUnknownEmail_stillDoesOnePasswordCheck_soItTakesAsLongAsAWrongPassword() {
        when(appUserRepository.findByEmail("nobody@demo.test")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("nobody@demo.test", "Whatever@123")))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(encoder, times(1)).matches(eq("Whatever@123"), anyString());
    }

    @Test
    void login_forAnInactiveUser_isRefused_evenWithTheRightPassword() {
        when(appUserRepository.findByEmail("rohan.mehta@demo.test"))
                .thenReturn(Optional.of(storedUser(AppUser.Role.PATIENT, PATIENT_ID, null, false)));

        assertThatThrownBy(() -> service.login(new LoginRequest("rohan.mehta@demo.test", "Demo@12345")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(jwtIssuer, never()).issue(any(), any(), any(), any(), any());
    }

    @Test
    void login_withAPasswordOver72Bytes_isRefused_withoutLookingTheUserUp() {
        assertThatThrownBy(() -> service.login(new LoginRequest("rohan.mehta@demo.test", "a".repeat(73))))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(appUserRepository, never()).findByEmail(anyString());
    }

    // ------------------------------------------------------------------ change password

    private AppUser userWithDemoPassword() {
        return AppUser.builder().userId(USER_ID).email("rohan.mehta@demo.test").passwordHash(DEMO_HASH)
                .role(AppUser.Role.PATIENT).patientId(PATIENT_ID).active(true).build();
    }

    @Test
    void changePassword_savesAHashOfTheNewPassword_thatLogsInAfterwards() {
        AppUser user = userWithDemoPassword();
        when(appUserRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        service.changePassword(USER_ID, new ChangePasswordRequest("Demo@12345", "Newer@67890"));

        assertThat(user.getPasswordHash()).isNotEqualTo(DEMO_HASH);
        assertThat(encoder.matches("Newer@67890", user.getPasswordHash())).isTrue();
        assertThat(encoder.matches("Demo@12345", user.getPasswordHash())).isFalse();
        verify(appUserRepository).save(user);
    }

    @Test
    void changePassword_aWrongCurrentPassword_isRefused_andNothingChanges() {
        AppUser user = userWithDemoPassword();
        when(appUserRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.changePassword(USER_ID, new ChangePasswordRequest("Wrong@12345", "Newer@67890")))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("current password");
        assertThat(user.getPasswordHash()).isEqualTo(DEMO_HASH);
        verify(appUserRepository, never()).save(any(AppUser.class));
    }

    @Test
    void changePassword_theSamePasswordAgain_isRefused() {
        when(appUserRepository.findById(USER_ID)).thenReturn(Optional.of(userWithDemoPassword()));

        assertThatThrownBy(() -> service.changePassword(USER_ID, new ChangePasswordRequest("Demo@12345", "Demo@12345")))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("different");
    }

    @Test
    void changePassword_aPasswordLongerThan72Bytes_isRefused() {
        String tooLong = "a".repeat(73);

        assertThatThrownBy(() -> service.changePassword(USER_ID, new ChangePasswordRequest("Demo@12345", tooLong)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("72");
        verify(appUserRepository, never()).save(any(AppUser.class));
    }

    @Test
    void changePassword_forAnUnknownOrSwitchedOffLogin_saysInvalidCredentials() {
        AppUser off = userWithDemoPassword();
        off.setActive(false);
        when(appUserRepository.findById(USER_ID)).thenReturn(Optional.of(off));

        assertThatThrownBy(() -> service.changePassword(USER_ID, new ChangePasswordRequest("Demo@12345", "Newer@67890")))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> service.changePassword(UUID.randomUUID(), new ChangePasswordRequest("Demo@12345", "Newer@67890")))
                .isInstanceOf(InvalidCredentialsException.class);
    }
}
