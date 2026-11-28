package com.chirag.prescriptionservice.repository;

import com.chirag.prescriptionservice.entity.Prescriber;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrescriberRepository extends JpaRepository<Prescriber, Long> {

    boolean existsByRegistrationNumber(String registrationNumber);
}
