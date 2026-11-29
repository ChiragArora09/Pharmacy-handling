package com.chirag.prescriptionservice.repository;

import com.chirag.prescriptionservice.entity.RenewalRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RenewalRepository extends JpaRepository<RenewalRequest, UUID> {

    boolean existsByPrescriptionIdAndStatus(UUID prescriptionId, RenewalRequest.Status status);

    List<RenewalRequest> findTop100ByPatientIdOrderByRequestedAtDescRenewalIdDesc(UUID patientId);

    List<RenewalRequest> findTop100ByPharmacyIdOrderByRequestedAtDescRenewalIdDesc(UUID pharmacyId);

    List<RenewalRequest> findTop100ByPharmacyIdAndStatusOrderByRequestedAtDescRenewalIdDesc(UUID pharmacyId, RenewalRequest.Status status);
}
