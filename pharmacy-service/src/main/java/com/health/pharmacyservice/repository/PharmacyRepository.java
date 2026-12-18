package com.health.pharmacyservice.repository;

import com.health.pharmacyservice.entity.Pharmacy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PharmacyRepository extends JpaRepository<Pharmacy, UUID> {

    List<Pharmacy> findByActiveTrueOrderByNameAsc();

    List<Pharmacy> findByActiveTrueAndCityIgnoreCaseOrderByNameAsc(String city);
}
