package com.chirag.pharmacyservice.job;

import com.chirag.pharmacyservice.dto.response.MaintenanceResult;
import com.chirag.pharmacyservice.exception.PrescriptionServiceUnavailableException;
import com.chirag.pharmacyservice.service.FillService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StaleFillJobTest {

    private static final UUID A = UUID.fromString("c0000000-0000-4000-8000-00000000000a");
    private static final UUID B = UUID.fromString("c0000000-0000-4000-8000-00000000000b");
    private static final UUID C = UUID.fromString("c0000000-0000-4000-8000-00000000000c");

    @Test
    void oneProblemDoesNotStopTheRest() {
        FillService service = mock(FillService.class);
        when(service.findStaleFillIds()).thenReturn(List.of(A, B, C));
        when(service.failStaleFill(A)).thenReturn(true);
        when(service.failStaleFill(B)).thenThrow(new PrescriptionServiceUnavailableException("down"));
        when(service.failStaleFill(C)).thenReturn(false);

        MaintenanceResult result = new StaleFillJob(service).run();

        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(1);
        verify(service).failStaleFill(C);
    }

    @Test
    void nothingStale_nothingDone() {
        FillService service = mock(FillService.class);
        when(service.findStaleFillIds()).thenReturn(List.of());

        assertThat(new StaleFillJob(service).run()).isEqualTo(new MaintenanceResult(0, 0));
    }
}
