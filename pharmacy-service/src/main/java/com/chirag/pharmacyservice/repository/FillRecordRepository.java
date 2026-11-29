package com.chirag.pharmacyservice.repository;

import com.chirag.pharmacyservice.entity.FillRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FillRecordRepository extends JpaRepository<FillRecord, UUID> {

    // The repeat of a request: the same patient and the same key.
    Optional<FillRecord> findByPatientIdAndIdempotencyKey(UUID patientId, String idempotencyKey);

    // The newest 100 are enough for a screen.
    List<FillRecord> findTop100ByPatientIdOrderByRequestedAtDescFillRecordIdDesc(UUID patientId);

    List<FillRecord> findTop100ByPharmacy_PharmacyIdOrderByRequestedAtDescFillRecordIdDesc(UUID pharmacyId);

    List<FillRecord> findTop100ByPharmacy_PharmacyIdAndFillStatusOrderByRequestedAtDescFillRecordIdDesc(
            UUID pharmacyId, FillRecord.FillStatus status);

    // All the fills of one prescription (a prescription has few). The service keeps only the ones the caller may see.
    List<FillRecord> findTop100ByPrescriptionIdOrderByRequestedAtDescFillRecordIdDesc(UUID prescriptionId);

    // For the daily numbers: this pharmacy's fills requested from (included) up to (not included).
    List<FillRecord> findByPharmacy_PharmacyIdAndRequestedAtGreaterThanEqualAndRequestedAtLessThan(
            UUID pharmacyId, LocalDateTime from, LocalDateTime to);

    // For the pharmacy's queue summary.
    long countByPharmacy_PharmacyIdAndFillStatus(UUID pharmacyId, FillRecord.FillStatus status);

    // For the daily job: open fills that have not moved since the cutoff.
    List<FillRecord> findByFillStatusInAndUpdatedAtBefore(Collection<FillRecord.FillStatus> statuses, LocalDateTime cutoff);
}
