package com.chirag.patientservice.exception;

// Wrong email or password, or a switched-off login. One message for all of them, so the answer never
// tells a stranger which emails have an account.
public class InvalidCredentialsException extends RuntimeException {
    public InvalidCredentialsException() {
        super("Invalid email or password");
    }
}
