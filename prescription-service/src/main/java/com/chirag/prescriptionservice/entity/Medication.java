package com.chirag.prescriptionservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "medications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Medication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "medication_id")
    private Long medicationId;

    // The catalogue code of the product, for example "IN-MED-0014".
    @Column(name = "product_code", nullable = false, unique = true, length = 20)
    private String productCode;

    // The product name on the package, brand or generic, for example "Dolo 650".
    @Column(name = "name", nullable = false, length = 255)
    private String name;

    // The drug itself, for example "paracetamol". A brand and a generic product share it.
    @Column(name = "generic_name", nullable = false, length = 255)
    private String genericName;

    @Column(name = "strength", nullable = false, length = 50)
    private String strength;

    @Column(name = "form", nullable = false, length = 50)
    private String form;

    // Controlled drugs show "Call the pharmacy first" in search.
    @Column(name = "is_controlled", nullable = false)
    private boolean controlled;

    // Built by the database from generic name, strength and form (see V1__init.sql), for example
    // "paracetamol:650mg:tablet". Read only: a medication that was just saved shows null here
    // until it is read again, so MedicationService refreshes it right after saving.
    @Column(name = "drug_key", insertable = false, updatable = false, length = 400)
    private String drugKey;

    // Plain-language information for patients (see V5__medicine_info_and_search.sql). A list is stored as
    // lines, one item per line. The text is general guidance and never replaces the doctor's advice.
    @Column(name = "about", length = 500)
    private String about;

    @Column(name = "uses", length = 1500)
    private String uses;

    @Column(name = "how_to_take", length = 1500)
    private String howToTake;

    @Column(name = "side_effects", length = 1500)
    private String sideEffects;

    @Column(name = "warnings", length = 1500)
    private String warnings;

    // Built by the database: lower case "name generic-name strength form". Search reads it. Read only.
    @Column(name = "search_text", insertable = false, updatable = false, length = 700)
    private String searchText;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
