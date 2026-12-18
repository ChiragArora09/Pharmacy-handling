package com.health.apigateway.rules;

import java.time.Duration;

// One limit: "at most <limit> calls of this kind per <window>, for each person (or each address)".
// The count is kept per window of fixed length (for example each clock hour of 3600 seconds): the first call
// of a window starts at 1, and when the window ends a new count starts. That is easy to explain and to test.
public record RateRule(String name, String method, String pathPrefix, int limit, Duration window, Subject subject) {

    public enum Subject { USER, IP }

    public boolean matches(String requestMethod, String path) {
        if (!method.equalsIgnoreCase(requestMethod) || path == null) {
            return false;
        }
        return path.equals(pathPrefix) || path.startsWith(pathPrefix.endsWith("/") ? pathPrefix : pathPrefix + "/");
    }

    // The Redis key: rule name, who, and which window it is (seconds since 1970 divided by the window length).
    public String key(String who, long nowEpochSeconds) {
        return "rl:" + name + ":" + who + ":" + (nowEpochSeconds / window.toSeconds());
    }

    // count is how many calls this person has made in this window, including the current one.
    public RateDecision decide(long count, long nowEpochSeconds) {
        long windowSeconds = window.toSeconds();
        long retryAfter = windowSeconds - (nowEpochSeconds % windowSeconds);
        return new RateDecision(count <= limit, count, limit, retryAfter);
    }
}
