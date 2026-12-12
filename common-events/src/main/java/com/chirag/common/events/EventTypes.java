package com.chirag.common.events;

// The "type" written inside every event, so a reader can tell what it holds without knowing the topic.
public final class EventTypes {

    public static final String REFILL_DUE = "refill.due";
    public static final String FILL_STATUS_CHANGED = "fill.status-changed";
    public static final String STOCK_UPDATED = "pharmacy.stock-updated";
    public static final String PHARMACY_UPDATED = "pharmacy.updated";

    private EventTypes() {
    }
}
