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
import com.chirag.patientservice.mapper.PatientMapper;
import com.chirag.patientservice.repository.AppUserRepository;
import com.chirag.patientservice.repository.NotificationPreferenceRepository;
import com.chirag.patientservice.repository.PatientRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

// Register a patient and log in. A login gives back a signed token that carries the role and the
// patient or pharmacy id, so no other service has to ask patient-service who the caller is.
@Service
public class AuthService {

    // BCrypt only reads the first 72 bytes of a password, so a longer one is refused instead of being cut short.
    static final int MAX_PASSWORD_BYTES = 72;

    private final PatientRepository patientRepository;
    private final AppUserRepository appUserRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtIssuer jwtIssuer;
    private final Duration tokenLifetime;

    // The hash of a password nobody has. An unknown email is checked against it, so a login with an unknown
    // email takes as long as a login with a wrong password.
    private final String dummyHash;

    public AuthService(PatientRepository patientRepository,
                       AppUserRepository appUserRepository,
                       NotificationPreferenceRepository preferenceRepository,
                       PasswordEncoder passwordEncoder,
                       JwtIssuer jwtIssuer,
                       @Value("${app.security.jwt.expiry-minutes:60}") long expiryMinutes) {
        this.patientRepository = patientRepository;
        this.appUserRepository = appUserRepository;
        this.preferenceRepository = preferenceRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtIssuer = jwtIssuer;
        this.tokenLifetime = Duration.ofMinutes(expiryMinutes);
        this.dummyHash = passwordEncoder.encode("a-password-nobody-has");
    }

    // A new patient gets a profile, a login and one reminder channel switched on (email, 3 days before).
    @Transactional
    public PatientResponse register(RegisterRequest request) {
        if (tooLong(request.password())) {
            throw new BusinessRuleViolationException("The password is too long: 72 bytes at most");
        }
        String email = Emails.normalize(request.email());
        if (patientRepository.existsByEmail(email) || appUserRepository.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists");
        }

        Patient patient = patientRepository.save(Patient.builder()
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .dateOfBirth(request.dateOfBirth())
                .email(email)
                .phone(blankToNull(request.phone()))
                .build());

        appUserRepository.save(AppUser.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(request.password()))
                .role(AppUser.Role.PATIENT)
                .patientId(patient.getPatientId())
                .build());

        preferenceRepository.save(NotificationPreference.builder()
                .patient(patient)
                .channel(NotificationPreference.Channel.EMAIL)
                .enabled(true)
                .reminderDaysBefore(PreferenceService.DEFAULT_REMINDER_DAYS)
                .build());

        return PatientMapper.toPatientResponse(patient);
    }

    public LoginResponse login(LoginRequest request) {
        if (tooLong(request.password())) {
            throw new InvalidCredentialsException();
        }
        Optional<AppUser> found = appUserRepository.findByEmail(Emails.normalize(request.email()));
        if (found.isEmpty()) {
            passwordEncoder.matches(request.password(), dummyHash);
            throw new InvalidCredentialsException();
        }

        AppUser user = found.get();
        boolean passwordOk = passwordEncoder.matches(request.password(), user.getPasswordHash());
        if (!passwordOk || !user.isActive()) {
            throw new InvalidCredentialsException();
        }

        Role role = Role.valueOf(user.getRole().name());
        JwtIssuer.IssuedToken token = jwtIssuer.issue(
                user.getUserId(), role, user.getPatientId(), user.getPharmacyId(), tokenLifetime);
        return new LoginResponse(
                token.value(), "Bearer", tokenLifetime.toSeconds(),
                user.getUserId(), role, user.getPatientId(), user.getPharmacyId());
    }

    // A logged-in person (patient or pharmacy) changes their own password. The current one must be right.
    // A token made before the change stays valid until it expires (60 minutes by default).
    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        if (tooLong(request.newPassword())) {
            throw new BusinessRuleViolationException("The password is too long: 72 bytes at most");
        }
        AppUser user = appUserRepository.findById(userId)
                .filter(AppUser::isActive)
                .orElseThrow(InvalidCredentialsException::new);
        if (tooLong(request.currentPassword()) || !passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessRuleViolationException("The current password is not correct");
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new BusinessRuleViolationException("The new password must be different from the current one");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        appUserRepository.save(user);
    }

    private static boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
