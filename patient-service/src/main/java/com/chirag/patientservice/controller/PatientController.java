package com.chirag.patientservice.controller;

import com.chirag.common.security.CurrentUser;
import com.chirag.patientservice.dto.request.AddInsuranceRequest;
import com.chirag.patientservice.dto.request.DeactivateAccountRequest;
import com.chirag.patientservice.dto.request.UpdatePatientRequest;
import com.chirag.patientservice.dto.request.UpdatePreferenceRequest;
import com.chirag.patientservice.dto.response.InsuranceResponse;
import com.chirag.patientservice.dto.response.PatientLookupResponse;
import com.chirag.patientservice.dto.response.PatientResponse;
import com.chirag.patientservice.dto.response.PreferenceResponse;
import com.chirag.patientservice.entity.NotificationPreference;
import com.chirag.patientservice.service.AccountService;
import com.chirag.patientservice.service.InsuranceService;
import com.chirag.patientservice.service.PatientService;
import com.chirag.patientservice.service.PreferenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

// Two checks guard each patient endpoint:
//   1. @PreAuthorize: the role must be PATIENT.
//   2. requireOwnPatient: the patientId in the URL must be the one in the caller's token.
// The id in the URL is only compared with the token. The token is what decides who the caller is.
@Tag(name = "Patients", description = "Profile, reminder preferences and insurance. A patient sees only their own data.")
@RestController
@RequestMapping("/api/v1/patients")
@RequiredArgsConstructor
public class PatientController {

    private final PatientService patientService;
    private final PreferenceService preferenceService;
    private final InsuranceService insuranceService;
    private final AccountService accountService;

    @Operation(summary = "Find a patient by exact email",
            description = "Pharmacy login only. A pharmacy uses this to get the patientId before it writes a prescription.")
    @PreAuthorize("hasRole('PHARMACY')")
    @GetMapping("/lookup")
    public PatientLookupResponse lookup(@RequestParam("email") String email) {
        return patientService.lookupByEmail(email);
    }

    @Operation(summary = "Read my profile", description = "Patient login only. The id must be your own.")
    @PreAuthorize("hasRole('PATIENT')")
    @GetMapping("/{patientId}")
    public PatientResponse getProfile(@PathVariable("patientId") UUID patientId) {
        CurrentUser.current().requireOwnPatient(patientId);
        return patientService.getProfile(patientId);
    }

    @Operation(summary = "Change my profile",
            description = "Patient login only. Changes the name, the phone number and the usual pharmacy. "
                    + "The email and the date of birth cannot be changed here.")
    @PreAuthorize("hasRole('PATIENT')")
    @PutMapping("/{patientId}")
    public PatientResponse updateProfile(@PathVariable("patientId") UUID patientId,
                                         @Valid @RequestBody UpdatePatientRequest request) {
        CurrentUser.current().requireOwnPatient(patientId);
        return patientService.updateProfile(patientId, request);
    }

    @Operation(summary = "Read my reminder preferences",
            description = "Patient login only. Always shows the three channels EMAIL, SMS and PUSH.")
    @PreAuthorize("hasRole('PATIENT')")
    @GetMapping("/{patientId}/preferences")
    public List<PreferenceResponse> getPreferences(@PathVariable("patientId") UUID patientId) {
        CurrentUser.current().requireOwnPatient(patientId);
        return preferenceService.list(patientId);
    }

    @Operation(summary = "Change one reminder channel",
            description = "Patient login only. reminderDaysBefore must be from 1 to 7.")
    @PreAuthorize("hasRole('PATIENT')")
    @PutMapping("/{patientId}/preferences/{channel}")
    public PreferenceResponse updatePreference(@PathVariable("patientId") UUID patientId,
                                               @PathVariable("channel") NotificationPreference.Channel channel,
                                               @Valid @RequestBody UpdatePreferenceRequest request) {
        CurrentUser.current().requireOwnPatient(patientId);
        return preferenceService.update(patientId, channel, request);
    }

    @Operation(summary = "Deactivate my account",
            description = "Patient login only, for your own account. Send your password to confirm. The login is switched off and all reminders stop; "
                    + "your prescriptions and fills stay as history. There is no undo in this version.")
    @PreAuthorize("hasRole('PATIENT')")
    @PostMapping("/{patientId}/deactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable("patientId") UUID patientId,
                           @Valid @RequestBody DeactivateAccountRequest request) {
        CurrentUser.current().requireOwnPatient(patientId);
        accountService.deactivate(patientId, request.password());
    }

    @Operation(summary = "List my insurance policies", description = "Patient login only. Newest first.")
    @PreAuthorize("hasRole('PATIENT')")
    @GetMapping("/{patientId}/insurance")
    public List<InsuranceResponse> listInsurance(@PathVariable("patientId") UUID patientId) {
        CurrentUser.current().requireOwnPatient(patientId);
        return insuranceService.list(patientId);
    }

    @Operation(summary = "Add an insurance policy", description = "Patient login only.")
    @PreAuthorize("hasRole('PATIENT')")
    @PostMapping("/{patientId}/insurance")
    public ResponseEntity<InsuranceResponse> addInsurance(@PathVariable("patientId") UUID patientId,
                                                          @Valid @RequestBody AddInsuranceRequest request) {
        CurrentUser.current().requireOwnPatient(patientId);
        return ResponseEntity.status(HttpStatus.CREATED).body(insuranceService.add(patientId, request));
    }

    @Operation(summary = "Change an insurance policy",
            description = "Patient login only. Send all three fields; they replace the old ones. 404 when the policy is not yours.")
    @PreAuthorize("hasRole('PATIENT')")
    @PutMapping("/{patientId}/insurance/{planId}")
    public InsuranceResponse updateInsurance(@PathVariable("patientId") UUID patientId,
                                             @PathVariable("planId") Long planId,
                                             @Valid @RequestBody AddInsuranceRequest request) {
        CurrentUser.current().requireOwnPatient(patientId);
        return insuranceService.update(patientId, planId, request);
    }

    @Operation(summary = "Remove an insurance policy", description = "Patient login only.")
    @PreAuthorize("hasRole('PATIENT')")
    @DeleteMapping("/{patientId}/insurance/{planId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteInsurance(@PathVariable("patientId") UUID patientId,
                                @PathVariable("planId") Long planId) {
        CurrentUser.current().requireOwnPatient(patientId);
        insuranceService.delete(patientId, planId);
    }
}
