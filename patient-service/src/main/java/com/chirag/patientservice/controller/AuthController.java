package com.chirag.patientservice.controller;

import com.chirag.common.security.CurrentUser;
import com.chirag.patientservice.dto.request.ChangePasswordRequest;
import com.chirag.patientservice.dto.request.LoginRequest;
import com.chirag.patientservice.dto.request.RegisterRequest;
import com.chirag.patientservice.dto.response.LoginResponse;
import com.chirag.patientservice.dto.response.MeResponse;
import com.chirag.patientservice.dto.response.PatientResponse;
import com.chirag.patientservice.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Login", description = "Register a patient and log in. The login answer holds the token for every other call.")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    // @SecurityRequirements with nothing inside means: Swagger sends no token for this call.
    @SecurityRequirements
    @Operation(summary = "Register a new patient",
            description = "Needs no login. Creates the patient, the login and one reminder channel (email, 3 days before). "
                    + "Copy the patientId from the answer.")
    @PostMapping("/register")
    public ResponseEntity<PatientResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @SecurityRequirements
    @Operation(summary = "Log in",
            description = "Needs no login. Copy accessToken, click Authorize at the top of the page and paste it there.")
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @Operation(summary = "Change my password",
            description = "Any logged-in person, for their own login. Send the current password and a new one (8 to 72 characters, different). "
                    + "400 when the current password is wrong. A token you already have keeps working until it expires.")
    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(CurrentUser.current().userId(), request);
    }

    @Operation(summary = "Who am I?",
            description = "Shows the role and the id the service reads from your token.")
    @GetMapping("/me")
    public MeResponse me() {
        CurrentUser user = CurrentUser.current();
        return new MeResponse(user.userId(), user.role(), user.patientId(), user.pharmacyId());
    }
}
