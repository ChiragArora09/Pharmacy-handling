package com.chirag.patientservice.repository;

import com.chirag.patientservice.entity.InsurancePlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InsurancePlanRepository extends JpaRepository<InsurancePlan, Long> {

    // Newest policy first.
    List<InsurancePlan> findByPatient_PatientIdOrderByEffectiveDateDescIdDesc(UUID patientId);

    // The patient id in the question is what stops one patient deleting another's policy.
    Optional<InsurancePlan> findByIdAndPatient_PatientId(Long id, UUID patientId);
}
