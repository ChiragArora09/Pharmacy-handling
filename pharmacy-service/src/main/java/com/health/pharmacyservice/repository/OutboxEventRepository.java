package com.health.pharmacyservice.repository;

import com.health.pharmacyservice.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    // Events not yet published, oldest first. The order matters: events with the same key must reach Kafka in the order they happened.
    List<OutboxEvent> findTop50BySentAtIsNullOrderByIdAsc();

    long countBySentAtIsNull();
}
