package com.chirag.notificationservice.repository;

import com.chirag.notificationservice.entity.NotificationLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, UUID> {

    Optional<NotificationLog> findByDedupeKey(String dedupeKey);

    Page<NotificationLog> findByPatientId(UUID patientId, Pageable pageable);

    Page<NotificationLog> findByPatientIdAndStatus(UUID patientId, NotificationLog.Status status, Pageable pageable);
}
