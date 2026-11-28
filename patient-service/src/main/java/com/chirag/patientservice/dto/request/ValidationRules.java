package com.chirag.patientservice.dto.request;

// Rules shared by more than one request.
public final class ValidationRules {

    // A phone number such as "+91 98450 12345" or "022-2345 6789".
    public static final String PHONE_REGEX = "^[+]?[0-9 ()-]{7,20}$";
    public static final String PHONE_MESSAGE = "must be a phone number such as +91 98450 12345";

    private ValidationRules() {
    }
}
