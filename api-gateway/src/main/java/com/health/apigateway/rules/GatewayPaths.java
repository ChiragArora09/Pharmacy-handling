package com.health.apigateway.rules;

import java.util.Locale;

// Which paths the gateway lets through, and which it never does.
public final class GatewayPaths {

    private GatewayPaths() {
    }

    // Paths that try to climb out of the route (../) or hide a dot or slash (%2e, %2f, %5c) are refused.
    // The app never sends such a path, so refusing them costs nothing and closes the /internal back door.
    public static boolean isSuspicious(String rawPath) {
        if (rawPath == null) {
            return true;
        }
        String p = rawPath.toLowerCase(Locale.ROOT);
        return p.contains("..") || p.contains("//") || p.contains("%2e") || p.contains("%2f")
                || p.contains("%5c") || p.contains("\\") || p.contains("%00") || p.contains(";");
    }

    // /internal is for services talking to each other. It is never reachable through the gateway.
    public static boolean isInternal(String path) {
        return path != null && (path.equals("/internal") || path.startsWith("/internal/"));
    }

    // The only calls that need no login token: login, register and the health check.
    public static boolean isPublic(String method, String path) {
        if (path == null) {
            return false;
        }
        if ("POST".equalsIgnoreCase(method) && (path.equals("/api/v1/auth/login") || path.equals("/api/v1/auth/register"))) {
            return true;
        }
        return "GET".equalsIgnoreCase(method) && (path.equals("/actuator/health") || path.startsWith("/actuator/health/"));
    }

    // The operator tools are reached through /api/v1/operator/... and are for the ADMIN login only.
    public static boolean isOperatorOnly(String path) {
        return path != null && path.startsWith("/api/v1/operator/");
    }
}
