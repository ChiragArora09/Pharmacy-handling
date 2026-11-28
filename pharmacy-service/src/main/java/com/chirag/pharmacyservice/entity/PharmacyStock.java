package com.chirag.pharmacyservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

// What one pharmacy says about one drug. One row per pharmacy and drug.
@Entity
@Table(name = "pharmacy_stock",
       uniqueConstraints = @UniqueConstraint(columnNames = {"pharmacy_id", "drug_key"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PharmacyStock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "stock_id")
    private Long stockId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pharmacy_id", nullable = false, columnDefinition = "CHAR(36)")
    private Pharmacy pharmacy;

    // The drug key built by prescription-service, for example "metformin:500mg:tablet".
    // It points into that service's data, so it is a plain column.
    @Column(name = "drug_key", nullable = false, length = 400)
    private String drugKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "stock_status", nullable = false)
    private StockStatus stockStatus;

    // Goes up by 1 on every change. A stale update is refused (409), and availability-service
    // ignores any event that is not newer than the one it already holds.
    // Leave it null when building a new row: Hibernate sets it.
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    // When the pharmacy last set this status. Search shows it as "last confirmed".
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public enum StockStatus {
        IN_STOCK, LOW, OUT
    }
}
