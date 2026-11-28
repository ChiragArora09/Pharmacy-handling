package com.chirag.patientservice.dto.response;

import com.chirag.patientservice.entity.NotificationPreference;

public record PreferenceResponse(
        NotificationPreference.Channel channel,
        boolean enabled,
        int reminderDaysBefore
) {}
