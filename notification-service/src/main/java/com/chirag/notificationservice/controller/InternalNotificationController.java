package com.chirag.notificationservice.controller;

import com.chirag.notificationservice.dto.ReminderRequest;
import com.chirag.notificationservice.dto.ReminderResult;
import com.chirag.notificationservice.service.ReminderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// For other services, not for people. The gateway (Step 7) never routes /internal to the outside.
@Tag(name = "Internal", description = "For other services. A service login or the ADMIN login is needed.")
@RestController
@RequestMapping("/internal/notifications")
public class InternalNotificationController {

    private final ReminderService reminderService;

    public InternalNotificationController(ReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @Operation(summary = "Send the reminder for one due prescription",
            description = "The scheduler calls this for every due prescription it finds. The service works out the stage "
                    + "(LEAD, DUE_DAY or OVERDUE), checks the patient's channels, and sends at most one message per channel and stage. "
                    + "Sending the same request again is safe: it answers duplicate and sends nothing. "
                    + "503 means patient-service did not answer; nothing was logged, so send the same request again later.")
    @PreAuthorize("hasAnyRole('SERVICE','ADMIN')")
    @PostMapping("/reminders")
    public ReminderResult reminder(@Valid @RequestBody ReminderRequest request) {
        return reminderService.remind(request);
    }
}
