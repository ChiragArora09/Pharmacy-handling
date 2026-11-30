package com.chirag.pharmacyservice.repository;

import com.chirag.pharmacyservice.entity.PharmacyStock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PharmacyStockRepository extends JpaRepository<PharmacyStock, Long> {

    List<PharmacyStock> findByPharmacy_PharmacyIdOrderByDrugKeyAsc(UUID pharmacyId);

    Optional<PharmacyStock> findByPharmacy_PharmacyIdAndDrugKey(UUID pharmacyId, String drugKey);

    // Every active pharmacy that has a stock row for this drug in one of the given statuses.
    @Query("select s from PharmacyStock s join fetch s.pharmacy p "
            + "where s.drugKey = :drugKey and s.stockStatus in :statuses and p.active = true")
    List<PharmacyStock> findAvailable(@Param("drugKey") String drugKey,
                                      @Param("statuses") Collection<PharmacyStock.StockStatus> statuses);
}
