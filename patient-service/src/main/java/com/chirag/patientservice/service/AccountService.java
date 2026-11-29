package com.chirag.patientservice.service;

import com.chirag.patientservice.entity.AppUser;
import com.chirag.patientservice.exception.BusinessRuleViolationException;
import com.chirag.patientservice.exception.ResourceNotFoundException;
import com.chirag.patientservice.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

// Closing an account. The patient's records stay (prescriptions and fills are medical history); the login is
// switched off, so nobody can log in, and all reminder channels are switched off.
@Service
@RequiredArgsConstructor
public class AccountService {

    private final AppUserRepository appUserRepository;
    private final PreferenceService preferenceService;
    private final PasswordEncoder passwordEncoder;

    // Asking twice is harmless. A token made before this call works until it expires (60 minutes by default).
    @Transactional
    public void deactivate(UUID patientId, String password) {
        AppUser user = appUserRepository.findByPatientId(patientId)
                .orElseThrow(() -> new ResourceNotFoundException("No login found for patient: " + patientId));
        if (!user.isActive()) {
            return;
        }
        if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BusinessRuleViolationException("The password is not correct");
        }
        user.setActive(false);
        appUserRepository.save(user);
        preferenceService.disableAll(patientId);
    }
}
