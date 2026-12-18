package com.health.availabilityservice.index;

import java.time.Instant;

// What one pharmacy last said about one drug, with the version of that statement.
// status is IN_STOCK, LOW or OUT. Kept in Redis as one line of text: STATUS|updatedAt|version.
public record StockEntry(String status, Instant updatedAt, long version) {

    public boolean hasStock() {
        return "IN_STOCK".equals(status) || "LOW".equals(status);
    }

    public String toText() {
        return status + "|" + updatedAt + "|" + version;
    }

    public static StockEntry parse(String text) {
        String[] parts = text.split("\\|");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Not a stock entry: " + text);
        }
        return new StockEntry(parts[0], Instant.parse(parts[1]), Long.parseLong(parts[2]));
    }
}
