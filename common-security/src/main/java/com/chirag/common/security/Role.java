package com.chirag.common.security;

// The four kinds of caller. A person logs in as PATIENT, PHARMACY or ADMIN. SERVICE is for one
// service calling another (no person is involved); a person cannot log in as SERVICE.
public enum Role {
    PATIENT,
    PHARMACY,
    ADMIN,
    SERVICE
}
