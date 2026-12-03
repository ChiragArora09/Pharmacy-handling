package com.chirag.notificationservice.controller;

import com.chirag.common.security.CurrentUser;
import com.chirag.notificationservice.dto.NotificationResponse;
import com.chirag.notificationservice.dto.PageResponse;
import com.chirag.notificationservice.exception.BusinessRuleViolationException;
import com.chirag.notificationservice.service.NotificationHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Notifications")
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationHistoryService history;

    public NotificationController(NotificationHistoryService history) {
        this.history = history;
    }

    @Operation(summary = "My notification history",
            description = "Patient login: the messages sent to you, newest first. ADMIN login: add patientId to read any patient, "
                    + "including skipped and failed rows.")
    @PreAuthorize("hasAnyRole('PATIENT','ADMIN')")
    @GetMapping
    public PageResponse<NotificationResponse> mine(
            @Parameter(description = "ADMIN only: whose history")
            @RequestParam(value = "patientId", required = false) UUID patientId,
            @Parameter(description = "Page number, starting at 0")
            @RequestParam(value = "page", defaultValue = "0") int page,
            @Parameter(description = "Page size, 1 to 100")
            @RequestParam(value = "size", defaultValue = "20") int size) {
        CurrentUser user = CurrentUser.current();
        if (user.isPatient()) {
            // A patient can only read their own history. A patientId in the URL is ignored.
            return history.history(user.patientId(), true, page, size);
        }
        if (patientId == null) {
            throw new BusinessRuleViolationException("Add patientId to choose whose history to read");
        }
        return history.history(patientId, false, page, size);
    }
}
