package com.chirag.pharmacyservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "pharmacies")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Pharmacy {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "pharmacy_id", columnDefinition = "CHAR(36)")
    private UUID pharmacyId;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    // The pharmacy's drug licence number, for example "MH-LIC-0001".
    @Column(name = "drug_licence_no", nullable = false, unique = true, length = 20)
    private String drugLicenceNo;

    @Column(name = "address_line1", nullable = false, length = 255)
    private String addressLine1;

    @Column(name = "address_line2", length = 255)
    private String addressLine2;

    @Column(name = "city", nullable = false, length = 100)
    private String city;

    // The full state name, for example "Maharashtra".
    @Column(name = "state", nullable = false, length = 50)
    private String state;

    // The 6-digit PIN code, for example "400050".
    @Column(name = "pin_code", nullable = false, length = 10)
    private String pinCode;

    @Column(name = "phone", length = 20)
    private String phone;

    // Where the pharmacy is. Travel search measures distance from here.
    @Column(name = "latitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    // IANA name such as "Asia/Kolkata". "Open now" is worked out in this zone.
    @Column(name = "time_zone", nullable = false, length = 50)
    private String timeZone;

    // A 24-hour pharmacy has no rows in pharmacy_hours.
    @Column(name = "is_24_hours", nullable = false)
    private boolean open24Hours;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
