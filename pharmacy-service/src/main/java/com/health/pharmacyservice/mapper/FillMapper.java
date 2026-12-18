package com.health.pharmacyservice.mapper;

import com.health.pharmacyservice.dto.response.FillHistoryResponse;
import com.health.pharmacyservice.dto.response.FillResponse;
import com.health.pharmacyservice.dto.response.StockResponse;
import com.health.pharmacyservice.entity.FillRecord;
import com.health.pharmacyservice.entity.FillStatusHistory;
import com.health.pharmacyservice.entity.PharmacyStock;

public final class FillMapper {

    private FillMapper() {
    }

    public static FillResponse toResponse(FillRecord fill) {
        return new FillResponse(
                fill.getFillRecordId(), fill.getPrescriptionId(), fill.getPatientId(),
                fill.getPharmacy().getPharmacyId(), fill.getPharmacy().getName(), fill.getPharmacy().getPhone(),
                fill.getMedicationName(), fill.getFillStatus(),
                fill.getRequestedAt(), fill.getFilledAt(), fill.getPickedUpAt(), fill.getNotes(), fill.getVersion());
    }

    public static FillHistoryResponse toResponse(FillStatusHistory row) {
        return new FillHistoryResponse(row.getFromStatus(), row.getToStatus(), row.getChangedBy(), row.getNote(), row.getChangedAt());
    }

    public static StockResponse toResponse(PharmacyStock stock) {
        return new StockResponse(stock.getDrugKey(), stock.getStockStatus(), stock.getVersion(), stock.getUpdatedAt());
    }
}
