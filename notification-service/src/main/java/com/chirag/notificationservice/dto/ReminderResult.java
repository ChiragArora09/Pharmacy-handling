package com.chirag.notificationservice.dto;

// What happened to one reminder request. The counts are per channel.
//   stage      LEAD, DUE_DAY or OVERDUE; null when it is too early for any reminder (notYet is true then)
//   sent       messages sent now
//   duplicate  already sent or skipped before (the repeat protection)
//   skipped    the patient has no usable contact: one SKIPPED row, no retries
//   failed     the sender failed; the same request tries again
public record ReminderResult(String stage, boolean notYet, int sent, int duplicate, int skipped, int failed) {

    public static ReminderResult tooEarly() {
        return new ReminderResult(null, true, 0, 0, 0, 0);
    }
}
