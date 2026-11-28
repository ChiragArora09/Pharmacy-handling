package com.chirag.patientservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

// One row per login. The role decides what the login may do. The login token (Step 3B)
// carries patientId or pharmacyId taken from this row, never from the request.
@Entity
@Table(name = "app_users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "user_id", columnDefinition = "CHAR(36)")
    private UUID userId;

    @Column(name = "email", nullable = false, unique = true, length = 255)
    private String email;

    // BCrypt hash. The real password is never stored.
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    private Role role;

    // Set only for role PATIENT. Same database, so the table has a real foreign key to patients.
    @Column(name = "patient_id", columnDefinition = "CHAR(36)")
    private UUID patientId;

    // Set only for role PHARMACY. It points into pharmacy-service, so there is no foreign key.
    @Column(name = "pharmacy_id", columnDefinition = "CHAR(36)")
    private UUID pharmacyId;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public enum Role {
        PATIENT, PHARMACY, ADMIN
    }
}
