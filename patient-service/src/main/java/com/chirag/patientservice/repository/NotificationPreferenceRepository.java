package com.chirag.patientservice.repository;

import com.chirag.patientservice.entity.NotificationPreference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, Long> {

    List<NotificationPreference> findByPatient_PatientId(UUID patientId);

    Optional<NotificationPreference> findByPatient_PatientIdAndChannel(UUID patientId, NotificationPreference.Channel channel);
}
