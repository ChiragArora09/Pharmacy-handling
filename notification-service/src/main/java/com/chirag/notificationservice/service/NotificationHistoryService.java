package com.chirag.notificationservice.service;

import com.chirag.notificationservice.dto.NotificationResponse;
import com.chirag.notificationservice.dto.PageResponse;
import com.chirag.notificationservice.entity.NotificationLog;
import com.chirag.notificationservice.repository.NotificationLogRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.UUID;

// A patient's notification history, newest first.
@Service
public class NotificationHistoryService {

    private final NotificationLogRepository logs;

    public NotificationHistoryService(NotificationLogRepository logs) {
        this.logs = logs;
    }

    // onlySent: a patient sees only the messages that really went out. An operator sees every row,
    // including SKIPPED and FAILED ones.
    public PageResponse<NotificationResponse> history(UUID patientId, boolean onlySent, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        PageRequest paging = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        var result = onlySent
                ? logs.findByPatientIdAndStatus(patientId, NotificationLog.Status.SENT, paging)
                : logs.findByPatientId(patientId, paging);
        return PageResponse.of(result.map(NotificationResponse::of));
    }
}
