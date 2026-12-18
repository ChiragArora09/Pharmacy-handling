package com.health.apigateway.rules;

// Who is calling, as far as the gateway needs to know: the user id and role from the login token,
// and the patient id for a patient (used to count that patient's requests).
public record Caller(String userId, String role, String patientId) {

    // The name a rate limit counts under: the patient id for a patient, otherwise the user id.
    public String rateKey() {
        return patientId != null && !patientId.isBlank() ? patientId : userId;
    }

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }
}
