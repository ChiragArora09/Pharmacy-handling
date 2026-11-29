package com.chirag.patientservice.dto.response;

import java.util.List;
import java.util.UUID;

// What notification-service needs to send a reminder: how to reach the patient and on which channels.
public record ContactResponse(
        UUID patientId,
        String firstName,
        String lastName,
        String email,
        String phone,
        // False after the patient deactivated the account: do not send reminders.
        boolean active,
        List<PreferenceResponse> preferences
) {}
