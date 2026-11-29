package com.chirag.pharmacyservice.service;

import com.chirag.pharmacyservice.entity.FillRecord.FillStatus;
import com.chirag.pharmacyservice.exception.BusinessRuleViolationException;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.CANCELLED;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.FAILED;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.IN_PROGRESS;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.OUT_OF_STOCK;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.PENDING;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.PICKED_UP;
import static com.chirag.pharmacyservice.entity.FillRecord.FillStatus.READY_FOR_PICKUP;

// The only moves a fill may make. PICKED_UP, FAILED and CANCELLED are the end: nothing moves after them.
//
//   PENDING          -> IN_PROGRESS, OUT_OF_STOCK, FAILED, CANCELLED (by the patient)
//   IN_PROGRESS      -> READY_FOR_PICKUP, OUT_OF_STOCK, FAILED
//   READY_FOR_PICKUP -> PICKED_UP, FAILED
//   OUT_OF_STOCK     -> IN_PROGRESS (the stock came), FAILED, CANCELLED (by the patient)
public final class FillStatusRules {

    private static final Map<FillStatus, Set<FillStatus>> ALLOWED = new EnumMap<>(FillStatus.class);

    // A fill in one of these is open: the patient is waiting and reminders are paused. It matches the
    // "open_prescription_id" column in the database, which allows one open fill per prescription.
    public static final Set<FillStatus> OPEN = EnumSet.of(PENDING, IN_PROGRESS, READY_FOR_PICKUP, OUT_OF_STOCK);

    static {
        ALLOWED.put(PENDING, EnumSet.of(IN_PROGRESS, OUT_OF_STOCK, FAILED, CANCELLED));
        ALLOWED.put(IN_PROGRESS, EnumSet.of(READY_FOR_PICKUP, OUT_OF_STOCK, FAILED));
        ALLOWED.put(READY_FOR_PICKUP, EnumSet.of(PICKED_UP, FAILED));
        ALLOWED.put(OUT_OF_STOCK, EnumSet.of(IN_PROGRESS, FAILED, CANCELLED));
        ALLOWED.put(PICKED_UP, EnumSet.noneOf(FillStatus.class));
        ALLOWED.put(FAILED, EnumSet.noneOf(FillStatus.class));
        ALLOWED.put(CANCELLED, EnumSet.noneOf(FillStatus.class));
    }

    private FillStatusRules() {
    }

    public static Set<FillStatus> allowedFrom(FillStatus from) {
        return ALLOWED.get(from);
    }

    public static boolean isOpen(FillStatus status) {
        return OPEN.contains(status);
    }

    public static void requireAllowed(FillStatus from, FillStatus to) {
        if (!ALLOWED.get(from).contains(to)) {
            String allowed = ALLOWED.get(from).isEmpty() ? "none, this fill is finished" : ALLOWED.get(from).toString();
            throw new BusinessRuleViolationException(
                    "A fill cannot move from " + from + " to " + to + ". Allowed from " + from + ": " + allowed);
        }
    }
}
