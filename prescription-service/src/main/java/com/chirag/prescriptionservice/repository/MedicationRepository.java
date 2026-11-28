package com.chirag.prescriptionservice.repository;

import com.chirag.prescriptionservice.entity.Medication;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicationRepository extends JpaRepository<Medication, Long> {

    boolean existsByProductCode(String productCode);

    // Medication search: the text may be part of the brand name or of the generic name, in any letter case.
    Page<Medication> findByNameContainingIgnoreCaseOrGenericNameContainingIgnoreCase(
            String name, String genericName, Pageable pageable);
}
