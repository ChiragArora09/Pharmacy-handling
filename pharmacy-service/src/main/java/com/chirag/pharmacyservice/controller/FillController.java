package com.chirag.pharmacyservice.controller;

import com.chirag.common.security.CurrentUser;
import com.chirag.pharmacyservice.dto.request.FillRequest;
import com.chirag.pharmacyservice.dto.request.StatusChangeRequest;
import com.chirag.pharmacyservice.dto.response.FillHistoryResponse;
import com.chirag.pharmacyservice.dto.response.FillResponse;
import com.chirag.pharmacyservice.dto.response.FillStatsResponse;
import com.chirag.pharmacyservice.dto.response.FillSummaryResponse;
import com.chirag.pharmacyservice.dto.response.MaintenanceResult;
import com.chirag.pharmacyservice.entity.FillRecord;
import com.chirag.pharmacyservice.job.StaleFillJob;
import com.chirag.pharmacyservice.service.FillService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

// Two layers of protection, as in the other services:
//   1. @PreAuthorize: which kinds of login may call it.
//   2. The service checks whose fill it is (FillAccess): a patient sees their own, a pharmacy its own.
@Tag(name = "Fills", description = "Refill requests and their status. A patient sees only their own fills; a pharmacy sees and moves only the fills at its own pharmacy.")
@RestController
@RequestMapping("/api/v1/fills")
@RequiredArgsConstructor
public class FillController {

    private final FillService fillService;
    private final StaleFillJob staleFillJob;

    @Operation(summary = "Request a refill",
            description = "Patient login only. The refill goes to the pharmacy that wrote the prescription. "
                    + "Send a new Idempotency-Key for each new request (any text up to 64 characters). "
                    + "Sending the same key again returns the same fill (200), so a double tap is safe. "
                    + "409 when the prescription cannot be filled now (the message says why). "
                    + "503 when the prescription service is not answering: nothing is created, try again.")
    @PreAuthorize("hasRole('PATIENT')")
    @PostMapping("/refill-requests")
    public ResponseEntity<FillResponse> requestRefill(
            @Parameter(description = "Any text up to 64 characters, new for each new request", example = "tap-2026-11-27-001")
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody FillRequest request) {
        FillService.RefillResult result = fillService.requestRefill(CurrentUser.current(), request.prescriptionId(), idempotencyKey);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.fill());
    }

    @Operation(summary = "Start the original (first) fill",
            description = "Pharmacy login only, for a prescription this pharmacy wrote. 409 when the first fill is already done or a fill is open.")
    @PreAuthorize("hasRole('PHARMACY')")
    @PostMapping("/start-original")
    public ResponseEntity<FillResponse> startOriginal(@Valid @RequestBody FillRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(fillService.startOriginal(CurrentUser.current(), request.prescriptionId()));
    }

    @Operation(summary = "List fills",
            description = "A patient login gets their own fills. A pharmacy login gets the fills at its own pharmacy (its queue). Newest first, at most 100. Filter with status and/or prescriptionId.")
    @PreAuthorize("hasAnyRole('PATIENT','PHARMACY')")
    @GetMapping
    public List<FillResponse> list(
            @Parameter(description = "Optional: only fills in this status")
            @RequestParam(value = "status", required = false) FillRecord.FillStatus status,
            @Parameter(description = "Optional: only the fills of this prescription")
            @RequestParam(value = "prescriptionId", required = false) UUID prescriptionId) {
        return fillService.list(CurrentUser.current(), status, prescriptionId);
    }

    @Operation(summary = "Queue summary",
            description = "Pharmacy login only. The number of fills at this pharmacy in each status, and how many are open.")
    @PreAuthorize("hasRole('PHARMACY')")
    @GetMapping("/summary")
    public FillSummaryResponse summary() {
        return fillService.summary(CurrentUser.current());
    }

    @Operation(summary = "Daily numbers",
            description = "Pharmacy login only. For each day: fills requested, picked up, failed and cancelled, plus the average hours "
                    + "to ready and to pickup. Without dates: the last 7 days. At most 31 days.")
    @PreAuthorize("hasRole('PHARMACY')")
    @GetMapping("/stats")
    public FillStatsResponse stats(
            @Parameter(description = "First day, e.g. 2026-11-01") @RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day, included, e.g. 2026-11-07") @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return fillService.stats(CurrentUser.current(), from, to);
    }

    @Operation(summary = "Get one fill")
    @PreAuthorize("hasAnyRole('PATIENT','PHARMACY','SERVICE')")
    @GetMapping("/{id}")
    public FillResponse getById(@PathVariable("id") UUID id) {
        return fillService.get(CurrentUser.current(), id);
    }

    @Operation(summary = "Status history of a fill", description = "One row for every move, oldest first.")
    @PreAuthorize("hasAnyRole('PATIENT','PHARMACY','SERVICE')")
    @GetMapping("/{id}/history")
    public List<FillHistoryResponse> history(@PathVariable("id") UUID id) {
        return fillService.history(CurrentUser.current(), id);
    }

    @Operation(summary = "Move a fill to a new status",
            description = "Pharmacy login only, for its own fills. Send the version you saw as expectedVersion. "
                    + "400 for a move that is not allowed (for example PENDING to PICKED_UP). "
                    + "409 when the version is old. PICKED_UP tells the prescription service to record the fill; FAILED resumes reminders.")
    @PreAuthorize("hasRole('PHARMACY')")
    @PostMapping("/{id}/status")
    public FillResponse changeStatus(@PathVariable("id") UUID id, @Valid @RequestBody StatusChangeRequest request) {
        return fillService.changeStatus(CurrentUser.current(), id, request);
    }

    @Operation(summary = "Cancel my refill request",
            description = "Patient login only, for their own fill. Allowed while the fill is PENDING or OUT_OF_STOCK. "
                    + "400 once the pharmacy has started it. Reminders resume.")
    @PreAuthorize("hasRole('PATIENT')")
    @PostMapping("/{id}/cancel")
    public FillResponse cancel(@PathVariable("id") UUID id) {
        return fillService.cancel(CurrentUser.current(), id);
    }

    @Operation(summary = "Run the stale-fill check now",
            description = "Admin login only. Does what the daily job does at 03:00: a fill open for 14 days without moving becomes FAILED and reminders resume.")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/maintenance/fail-stale")
    public MaintenanceResult failStale() {
        return staleFillJob.run();
    }
}
