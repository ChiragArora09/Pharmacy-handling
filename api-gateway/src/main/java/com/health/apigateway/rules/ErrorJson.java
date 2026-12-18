package com.health.apigateway.rules;

import java.time.Instant;

// The body of an error answer made by the gateway. Same five fields as the services use (timestamp, status,
// error, message, path), so the web app reads every error the same way.
public final class ErrorJson {

    private ErrorJson() {
    }

    public static String body(Instant now, int status, String error, String message, String path) {
        return "{\"timestamp\":\"" + now + "\",\"status\":" + status
                + ",\"error\":\"" + escape(error) + "\",\"message\":\"" + escape(message)
                + "\",\"path\":\"" + escape(path) + "\"}";
    }

    static String escape(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
