package com.chirag.notificationservice.service;

import com.chirag.notificationservice.dto.ReminderReason;
import com.chirag.notificationservice.service.ReminderPlanner.Stage;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReminderPlannerTest {

    private static final LocalDate DUE = LocalDate.of(2026, 12, 10);

    private static Stage stage(LocalDate today, int lead) {
        return ReminderPlanner.stageFor(DUE, today, lead, 3);
    }

    @Test
    void tooEarly_untilTheLeadTimeStarts() {
        assertThat(stage(DUE.minusDays(4), 3)).isNull();
        assertThat(stage(DUE.minusDays(30), 3)).isNull();
    }

    @Test
    void leadStage_fromTheLeadTimeUpToTheDayBeforeTheDueDate() {
        assertThat(stage(DUE.minusDays(3), 3)).isEqualTo(Stage.LEAD);
        assertThat(stage(DUE.minusDays(1), 3)).isEqualTo(Stage.LEAD);
    }

    @Test
    void theLeadTimeIsThePatientsOwn() {
        assertThat(stage(DUE.minusDays(5), 7)).isEqualTo(Stage.LEAD);
        assertThat(stage(DUE.minusDays(5), 1)).isNull();
        assertThat(stage(DUE.minusDays(1), 1)).isEqualTo(Stage.LEAD);
    }

    @Test
    void dueDayStage_onTheDueDateAndUntilTheOverdueWording() {
        assertThat(stage(DUE, 3)).isEqualTo(Stage.DUE_DAY);
        assertThat(stage(DUE.plusDays(1), 3)).isEqualTo(Stage.DUE_DAY);
        assertThat(stage(DUE.plusDays(2), 3)).isEqualTo(Stage.DUE_DAY);
    }

    @Test
    void overdueStage_threeOrMoreDaysAfter_soAMissedScanStillSendsTheRightStage() {
        assertThat(stage(DUE.plusDays(3), 3)).isEqualTo(Stage.OVERDUE);
        assertThat(stage(DUE.plusDays(9), 3)).isEqualTo(Stage.OVERDUE);
    }

    @Test
    void template_dependsOnTheReasonAndTheStage() {
        assertThat(ReminderPlanner.templateFor(ReminderReason.REFILL_DUE, Stage.LEAD)).isEqualTo("REFILL_DUE");
        assertThat(ReminderPlanner.templateFor(ReminderReason.REFILL_DUE, Stage.DUE_DAY)).isEqualTo("REFILL_DUE");
        assertThat(ReminderPlanner.templateFor(ReminderReason.REFILL_DUE, Stage.OVERDUE)).isEqualTo("REFILL_OVERDUE");
        // No refills left: always the "meet your doctor" message, at every stage.
        assertThat(ReminderPlanner.templateFor(ReminderReason.RENEWAL_NEEDED, Stage.LEAD)).isEqualTo("RENEWAL_NEEDED");
        assertThat(ReminderPlanner.templateFor(ReminderReason.RENEWAL_NEEDED, Stage.OVERDUE)).isEqualTo("RENEWAL_NEEDED");
    }

    @Test
    void dedupeKey_isTheSameForTheSameReminderAndDifferentOtherwise() {
        UUID rx = UUID.fromString("30000000-0000-4000-8000-000000000001");
        String key = ReminderPlanner.dedupeKey(rx, DUE, Stage.LEAD, "EMAIL");

        assertThat(key).isEqualTo(ReminderPlanner.dedupeKey(rx, DUE, Stage.LEAD, "EMAIL"));
        assertThat(key).isNotEqualTo(ReminderPlanner.dedupeKey(rx, DUE, Stage.DUE_DAY, "EMAIL"));
        assertThat(key).isNotEqualTo(ReminderPlanner.dedupeKey(rx, DUE.plusDays(30), Stage.LEAD, "EMAIL"));
        assertThat(key).isNotEqualTo(ReminderPlanner.dedupeKey(rx, DUE, Stage.LEAD, "NONE"));
    }
}
