package com.chirag.apigateway.rules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GatewayPathsTest {

    @Test
    void internalPathsAreInternal() {
        assertTrue(GatewayPaths.isInternal("/internal"));
        assertTrue(GatewayPaths.isInternal("/internal/patients/1/contact"));
        assertTrue(GatewayPaths.isInternal("/internal/scheduler/runs"));
    }

    @Test
    void ordinaryPathsAreNotInternal() {
        assertFalse(GatewayPaths.isInternal("/api/v1/internal"));
        assertFalse(GatewayPaths.isInternal("/internals"));
        assertFalse(GatewayPaths.isInternal("/api/v1/fills"));
        assertFalse(GatewayPaths.isInternal(null));
    }

    @Test
    void onlyLoginRegisterAndHealthNeedNoToken() {
        assertTrue(GatewayPaths.isPublic("POST", "/api/v1/auth/login"));
        assertTrue(GatewayPaths.isPublic("POST", "/api/v1/auth/register"));
        assertTrue(GatewayPaths.isPublic("GET", "/actuator/health"));
        assertTrue(GatewayPaths.isPublic("GET", "/actuator/health/liveness"));

        assertFalse(GatewayPaths.isPublic("GET", "/api/v1/auth/login"));
        assertFalse(GatewayPaths.isPublic("POST", "/api/v1/auth/password"));
        assertFalse(GatewayPaths.isPublic("GET", "/api/v1/patients/me"));
        assertFalse(GatewayPaths.isPublic("GET", "/actuator/env"));
        assertFalse(GatewayPaths.isPublic("GET", null));
    }

    @Test
    void tricksInThePathAreSuspicious() {
        assertTrue(GatewayPaths.isSuspicious("/api/v1/auth/../../internal/patients"));
        assertTrue(GatewayPaths.isSuspicious("/api/v1/%2e%2e/internal"));
        assertTrue(GatewayPaths.isSuspicious("/api/v1/%2E%2E/internal"));
        assertTrue(GatewayPaths.isSuspicious("//internal/patients"));
        assertTrue(GatewayPaths.isSuspicious("/api/v1/fills%2F..%2Finternal"));
        assertTrue(GatewayPaths.isSuspicious("/api\\v1"));
        assertTrue(GatewayPaths.isSuspicious("/api/v1/fills;jsessionid=1"));
        assertTrue(GatewayPaths.isSuspicious(null));
    }

    @Test
    void theAppsOwnPathsAreNotSuspicious() {
        assertFalse(GatewayPaths.isSuspicious("/api/v1/fills/3f2b8c1e-0000-4000-8000-000000000001"));
        assertFalse(GatewayPaths.isSuspicious("/api/v1/search/pharmacies"));
        assertFalse(GatewayPaths.isSuspicious("/api/v1/operator/scheduler/runs"));
    }

    @Test
    void operatorPathsAreOperatorOnly() {
        assertTrue(GatewayPaths.isOperatorOnly("/api/v1/operator/scheduler/runs"));
        assertFalse(GatewayPaths.isOperatorOnly("/api/v1/operatorx"));
        assertFalse(GatewayPaths.isOperatorOnly("/api/v1/fills"));
    }
}
