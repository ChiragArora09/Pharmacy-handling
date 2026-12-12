package com.chirag.common.events;

// The four topics that carry every event between services. The .v1 suffix is the version of the event format.
// A topic that keeps failing events has a dead-letter topic next to it, named with .DLT at the end.
public final class Topics {

    // A prescription is near or past its due date. Key: prescription id. Published by refill-scheduler-service.
    public static final String REFILL_DUE = "refill.due.v1";
    // A fill was requested or moved to a new status. Key: prescription id. Published by pharmacy-service.
    public static final String FILL_STATUS_CHANGED = "fill.status-changed.v1";
    // A pharmacy set a drug to In stock, Low or Out. Key: pharmacy id and drug key. Compacted.
    public static final String STOCK_UPDATED = "pharmacy.stock-updated.v1";
    // A pharmacy's location, phone, hours or time zone changed. Key: pharmacy id. Compacted.
    public static final String PHARMACY_UPDATED = "pharmacy.updated.v1";

    public static String deadLetterOf(String topic) {
        return topic + ".DLT";
    }

    private Topics() {
    }
}
