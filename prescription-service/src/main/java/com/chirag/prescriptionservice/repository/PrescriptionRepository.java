package com.chirag.prescriptionservice.repository;

import com.chirag.prescriptionservice.entity.Prescription;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface PrescriptionRepository extends JpaRepository<Prescription, UUID> {

    boolean existsByRxNumber(String rxNumber);

    List<Prescription> findByPatientIdOrderByWrittenDateDesc(UUID patientId);

    List<Prescription> findByPatientIdAndPharmacyIdOrderByWrittenDateDesc(UUID patientId, UUID pharmacyId);

    // The due list: active prescriptions whose next refill date is in the window, and that have no
    // refill open at the pharmacy (a refill that is already open must not be reminded about again).
    // The graph loads medication and prescriber in the same query, so a page of 50 does not run 100 more.
    @EntityGraph(attributePaths = {"medication", "prescriber"})
    Page<Prescription> findByStatusAndRefillRequestedAtIsNullAndNextRefillDueDateBetween(
            Prescription.Status status, LocalDate from, LocalDate to, Pageable pageable);

    // Daily job, part 1: the expiration date has passed. A prescription with a refill still open at
    // the pharmacy is left alone until that fill is finished.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Prescription p set p.status = :expired, p.nextRefillDueDate = null "
            + "where p.status = :active and p.expirationDate < :today and p.refillRequestedAt is null")
    int markExpired(@Param("active") Prescription.Status active,
                    @Param("expired") Prescription.Status expired,
                    @Param("today") LocalDate today);

    // Daily job, part 2: no refill is left and the last supply ran out before the cutoff date.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Prescription p set p.status = :completed "
            + "where p.status = :active and p.refillsRemaining = 0 and p.nextRefillDueDate < :cutoff")
    int markCompleted(@Param("active") Prescription.Status active,
                      @Param("completed") Prescription.Status completed,
                      @Param("cutoff") LocalDate cutoff);
}
