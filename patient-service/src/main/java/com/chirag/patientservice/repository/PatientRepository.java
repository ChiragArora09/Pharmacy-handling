package com.chirag.patientservice.repository;

import com.chirag.patientservice.entity.Patient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PatientRepository extends JpaRepository<Patient, UUID> {

    // The email is stored in lower case. Callers lower-case it before asking.
    Optional<Patient> findByEmail(String email);

    boolean existsByEmail(String email);
}
