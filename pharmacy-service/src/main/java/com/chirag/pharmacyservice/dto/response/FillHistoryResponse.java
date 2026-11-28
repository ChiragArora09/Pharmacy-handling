package com.chirag.pharmacyservice.dto.response;

import com.chirag.pharmacyservice.entity.FillRecord;

import java.time.LocalDateTime;

public record FillHistoryResponse(
        // Empty on the first row, written when the fill is created.
        FillRecord.FillStatus fromStatus,
        FillRecord.FillStatus toStatus,
        String changedBy,
        String note,
        LocalDateTime changedAt
) {}
