package com.chirag.prescriptionservice.repository;

import com.chirag.prescriptionservice.entity.Medication;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MedicationRepository extends JpaRepository<Medication, Long> {

    boolean existsByProductCode(String productCode);

    // The drug key is built by the database, so it is only read here. Used by pharmacy-service to check a stock entry.
    Optional<Medication> findFirstByDrugKey(String drugKey);

    // Medication search, word by word. Every word typed must match the START of a word in search_text
    // (lower case "name generic-name strength form"), so "al", "alprazolam 0.5 mg" and "Alprax 0.5" all work.
    // The service passes lower-case words that hold only letters, digits and . / - (no LIKE wildcards).
    // An empty word matches everything.
    @Query("""
            select m from Medication m
            where (m.searchText like concat(:t1, '%') or m.searchText like concat('% ', :t1, '%'))
              and (m.searchText like concat(:t2, '%') or m.searchText like concat('% ', :t2, '%'))
              and (m.searchText like concat(:t3, '%') or m.searchText like concat('% ', :t3, '%'))
              and (m.searchText like concat(:t4, '%') or m.searchText like concat('% ', :t4, '%'))
            """)
    Page<Medication> searchByWords(@Param("t1") String t1, @Param("t2") String t2,
                                   @Param("t3") String t3, @Param("t4") String t4, Pageable pageable);
}
