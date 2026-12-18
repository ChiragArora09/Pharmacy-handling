package com.health.patientservice.dto.response;

import com.health.patientservice.entity.NotificationPreference;

public record PreferenceResponse(
        NotificationPreference.Channel channel,
        boolean enabled,
        int reminderDaysBefore
) {}
