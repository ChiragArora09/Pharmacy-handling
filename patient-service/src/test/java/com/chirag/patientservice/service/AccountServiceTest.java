package com.chirag.patientservice.service;

import com.chirag.patientservice.entity.AppUser;
import com.chirag.patientservice.exception.BusinessRuleViolationException;
import com.chirag.patientservice.exception.ResourceNotFoundException;
import com.chirag.patientservice.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccountServiceTest {

    private static final UUID PATIENT_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final PasswordEncoder ENCODER = new BCryptPasswordEncoder(4);
    private static final String HASH = ENCODER.encode("Demo@12345");

    private AppUserRepository users;
    private PreferenceService preferences;
    private AccountService service;

    @BeforeEach
    void setUp() {
        users = mock(AppUserRepository.class);
        preferences = mock(PreferenceService.class);
        service = new AccountService(users, preferences, ENCODER);
    }

    private AppUser login(boolean active) {
        return AppUser.builder().userId(UUID.randomUUID()).email("rohan.mehta@demo.test").passwordHash(HASH)
                .role(AppUser.Role.PATIENT).patientId(PATIENT_ID).active(active).build();
    }

    @Test
    void deactivate_switchesTheLoginOff_andAllReminderChannels() {
        AppUser user = login(true);
        when(users.findByPatientId(PATIENT_ID)).thenReturn(Optional.of(user));

        service.deactivate(PATIENT_ID, "Demo@12345");

        assertThat(user.isActive()).isFalse();
        verify(users).save(user);
        verify(preferences).disableAll(PATIENT_ID);
    }

    @Test
    void deactivate_aWrongPassword_isRefused_andNothingChanges() {
        AppUser user = login(true);
        when(users.findByPatientId(PATIENT_ID)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.deactivate(PATIENT_ID, "Wrong@12345"))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("password");
        assertThat(user.isActive()).isTrue();
        verify(users, never()).save(any(AppUser.class));
        verify(preferences, never()).disableAll(any());
    }

    @Test
    void deactivate_aPasswordLongerThan72Bytes_isRefusedWithoutHashing() {
        when(users.findByPatientId(PATIENT_ID)).thenReturn(Optional.of(login(true)));

        assertThatThrownBy(() -> service.deactivate(PATIENT_ID, "a".repeat(73)))
                .isInstanceOf(BusinessRuleViolationException.class);
    }

    @Test
    void deactivate_whenAlreadyInactive_doesNothing() {
        when(users.findByPatientId(PATIENT_ID)).thenReturn(Optional.of(login(false)));

        service.deactivate(PATIENT_ID, "whatever");

        verify(users, never()).save(any(AppUser.class));
        verify(preferences, never()).disableAll(any());
    }

    @Test
    void deactivate_aPatientWithoutALogin_isNotFound() {
        when(users.findByPatientId(PATIENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deactivate(PATIENT_ID, "Demo@12345")).isInstanceOf(ResourceNotFoundException.class);
    }
}
