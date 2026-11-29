package com.chirag.patientservice.repository;

import com.chirag.patientservice.entity.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByEmail(String email);

    // The login of a patient. A patient has at most one.
    Optional<AppUser> findByPatientId(UUID patientId);

    boolean existsByEmail(String email);
}
