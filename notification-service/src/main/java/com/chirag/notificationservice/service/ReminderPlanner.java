package com.chirag.notificationservice.service;

import com.chirag.notificationservice.dto.ReminderReason;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

// The reminder rules in one place, with no database and no network, so they are easy to test.
//
// A due cycle gets up to three reminders per channel:
//   LEAD     from the patient's lead time (1 to 7 days, default 3) before the due date
//   DUE_DAY  on the due date
//   OVERDUE  3 or more days after the due date
// The stage follows from how far today is from the due date, not from an exact day. A scan that was missed for a day
// therefore still sends the right stage, and the repeat protection makes sure each stage goes out once.
public final class ReminderPlanner {

    public enum Stage {
        LEAD, DUE_DAY, OVERDUE
    }

    private ReminderPlanner() {
    }

    // null when it is too early: more than leadDays before the due date.
    public static Stage stageFor(LocalDate dueDate, LocalDate today, int leadDays, int overdueAfterDays) {
        long daysToDue = ChronoUnit.DAYS.between(today, dueDate);
        if (daysToDue <= -overdueAfterDays) {
            return Stage.OVERDUE;
        }
        if (daysToDue <= 0) {
            return Stage.DUE_DAY;
        }
        if (daysToDue <= leadDays) {
            return Stage.LEAD;
        }
        return null;
    }

    // Which message template to use. A prescription with no refills left always gets RENEWAL_NEEDED.
    public static String templateFor(ReminderReason reason, Stage stage) {
        if (reason == ReminderReason.RENEWAL_NEEDED) {
            return "RENEWAL_NEEDED";
        }
        return stage == Stage.OVERDUE ? "REFILL_OVERDUE" : "REFILL_DUE";
    }

    // Same key = same reminder. The database refuses a second row with the same key.
    // channel is EMAIL or SMS, or NONE for the SKIPPED row of a patient who cannot be reached.
    public static String dedupeKey(UUID prescriptionId, LocalDate dueDate, Stage stage, String channel) {
        return "REMINDER:" + prescriptionId + ":" + dueDate + ":" + stage + ":" + channel;
    }
}
