package com.chirag.patientservice.service;

import java.util.Locale;

// Emails are stored in lower case, so "Priya.Nair@Demo.test" and "priya.nair@demo.test" are one person.
public final class Emails {

    private Emails() {
    }

    public static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
