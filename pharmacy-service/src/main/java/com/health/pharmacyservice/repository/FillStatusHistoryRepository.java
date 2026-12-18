package com.health.pharmacyservice.repository;

import com.health.pharmacyservice.entity.FillStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FillStatusHistoryRepository extends JpaRepository<FillStatusHistory, Long> {

    // Oldest first: the story of the fill from the top.
    List<FillStatusHistory> findByFillRecord_FillRecordIdOrderByHistoryIdAsc(UUID fillRecordId);
}
