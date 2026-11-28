package com.chirag.pharmacyservice.repository;

import com.chirag.pharmacyservice.entity.PharmacyStock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PharmacyStockRepository extends JpaRepository<PharmacyStock, Long> {

    List<PharmacyStock> findByPharmacy_PharmacyIdOrderByDrugKeyAsc(UUID pharmacyId);

    Optional<PharmacyStock> findByPharmacy_PharmacyIdAndDrugKey(UUID pharmacyId, String drugKey);
}
