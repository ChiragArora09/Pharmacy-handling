package com.chirag.notificationservice.dto;

import com.chirag.notificationservice.entity.NotificationLog;

import java.time.LocalDateTime;
import java.util.UUID;

// One line of a patient's history.
public record NotificationResponse(
        UUID notificationId,
        UUID prescriptionId,
        String templateCode,
        String channel,
        String status,
        String subject,
        String message,
        LocalDateTime sentAt,
        LocalDateTime createdAt
) {
    public static NotificationResponse of(NotificationLog log) {
        return new NotificationResponse(log.getNotificationId(), log.getPrescriptionId(), log.getTemplateCode(),
                log.getChannel() == null ? null : log.getChannel().name(), log.getStatus().name(),
                log.getSubject(), log.getMessage(), log.getSentAt(), log.getCreatedAt());
    }
}
