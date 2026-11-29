package com.chirag.pharmacyservice.service;

import com.chirag.pharmacyservice.entity.FillRecord.FillStatus;
import com.chirag.pharmacyservice.exception.BusinessRuleViolationException;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.CANCELLED;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.FAILED;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.IN_PROGRESS;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.OUT_OF_STOCK;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.PENDING;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.PICKED_UP;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.READY_FOR_PICKUP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Every one of the 49 (from, to) pairs is checked against the table in the design.
class FillStatusRulesTest {

    @Test
    void everyPair_isAllowedExactlyWhenTheTableSaysSo() {
        for (FillStatus from : FillStatus.values()) {
            Set<FillStatus> expected = switch (from) {
                case PENDING -> EnumSet.of(IN_PROGRESS, OUT_OF_STOCK, FAILED, CANCELLED);
                case IN_PROGRESS -> EnumSet.of(READY_FOR_PICKUP, OUT_OF_STOCK, FAILED);
                case READY_FOR_PICKUP -> EnumSet.of(PICKED_UP, FAILED);
                case OUT_OF_STOCK -> EnumSet.of(IN_PROGRESS, FAILED, CANCELLED);
                case PICKED_UP, FAILED, CANCELLED -> EnumSet.noneOf(FillStatus.class);
            };
            for (FillStatus to : FillStatus.values()) {
                if (expected.contains(to)) {
                    FillStatusRules.requireAllowed(from, to);
                } else {
                    assertThatThrownBy(() -> FillStatusRules.requireAllowed(from, to))
                            .as(from + " -> " + to)
                            .isInstanceOf(BusinessRuleViolationException.class);
                }
            }
        }
    }

    @Test
    void pendingStraightToPickedUp_isRefusedWithAClearMessage() {
        assertThatThrownBy(() -> FillStatusRules.requireAllowed(PENDING, PICKED_UP))
                .hasMessageContaining("cannot move from PENDING to PICKED_UP")
                .hasMessageContaining("IN_PROGRESS");
    }

    @Test
    void aFinishedFillSaysThereIsNothingAfterIt() {
        assertThatThrownBy(() -> FillStatusRules.requireAllowed(PICKED_UP, IN_PROGRESS))
                .hasMessageContaining("finished");
    }

    @Test
    void openStatuses_matchTheDatabaseOpenFlag() {
        // The same four statuses as the generated column open_prescription_id in V1__init.sql.
        assertThat(FillStatusRules.OPEN).containsExactlyInAnyOrder(PENDING, IN_PROGRESS, READY_FOR_PICKUP, OUT_OF_STOCK);
        assertThat(FillStatusRules.isOpen(PICKED_UP)).isFalse();
        assertThat(FillStatusRules.isOpen(FAILED)).isFalse();
        assertThat(FillStatusRules.isOpen(CANCELLED)).isFalse();
    }

    @Test
    void aFillThatIsBeingPrepared_cannotBeCancelled() {
        assertThatThrownBy(() -> FillStatusRules.requireAllowed(IN_PROGRESS, CANCELLED))
                .hasMessageContaining("cannot move from IN_PROGRESS to CANCELLED");
        assertThatThrownBy(() -> FillStatusRules.requireAllowed(READY_FOR_PICKUP, CANCELLED))
                .isInstanceOf(BusinessRuleViolationException.class);
    }
}
