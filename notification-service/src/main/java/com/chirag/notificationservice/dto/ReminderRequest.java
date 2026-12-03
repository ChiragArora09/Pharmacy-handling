package com.chirag.notificationservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

// One due prescription, as the scheduler reports it. notification-service decides by itself which reminder
// stage applies today and whether it was sent before.
public record ReminderRequest(
        @NotNull UUID patientId,
        @NotNull UUID prescriptionId,
        @NotNull ReminderReason reason,
        @NotNull LocalDate dueDate,
        @NotBlank @Size(max = 150) String medicationName,
        @Size(max = 150) String pharmacyName,
        @Size(max = 30) String pharmacyPhone,
        // The day the scan runs for. Empty means today in India. An operator can set it to run a scan for another day.
        LocalDate scanDate
) {}
