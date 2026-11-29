package com.chirag.pharmacyservice.repository;

import com.chirag.pharmacyservice.entity.PharmacyHours;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PharmacyHoursRepository extends JpaRepository<PharmacyHours, Long> {

    List<PharmacyHours> findByPharmacy_PharmacyIdIn(Collection<UUID> pharmacyIds);
}
