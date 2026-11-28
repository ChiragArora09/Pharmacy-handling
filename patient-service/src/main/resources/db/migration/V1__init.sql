-- patient-service: final schema (Step 2).
-- Tables: patients, notification_preferences, insurance_plans, app_users.
-- A reference to another service's data is a plain column with no foreign key,
-- because each service owns its own database.

CREATE TABLE patients (
    patient_id             CHAR(36)     NOT NULL PRIMARY KEY,
    first_name             VARCHAR(100) NOT NULL,
    last_name              VARCHAR(100) NOT NULL,
    date_of_birth          DATE         NOT NULL,
    email                  VARCHAR(255) NOT NULL UNIQUE,
    phone                  VARCHAR(20),
    -- A pharmacy in pharmacy-service. No FK: that table is in another database.
    preferred_pharmacy_id  CHAR(36),
    created_at             TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at             TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE notification_preferences (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id            CHAR(36)     NOT NULL,
    channel               ENUM('EMAIL','SMS','PUSH') NOT NULL,
    enabled               BOOLEAN      NOT NULL DEFAULT TRUE,
    -- How many days before the due date the first reminder goes out. 1 to 7 only,
    -- so every reminder stays inside the scheduler's 7-day scan window.
    reminder_days_before  INT          NOT NULL DEFAULT 3,
    created_at            TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at            TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_notifpref_patient FOREIGN KEY (patient_id) REFERENCES patients(patient_id),
    CONSTRAINT uq_patient_channel UNIQUE (patient_id, channel),
    CONSTRAINT chk_reminder_days CHECK (reminder_days_before BETWEEN 1 AND 7)
) ENGINE=InnoDB;

CREATE TABLE insurance_plans (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id       CHAR(36)     NOT NULL,
    plan_name        VARCHAR(150) NOT NULL,
    member_id        VARCHAR(50)  NOT NULL,
    group_number     VARCHAR(50),
    effective_date   DATE         NOT NULL,
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_insurance_patient FOREIGN KEY (patient_id) REFERENCES patients(patient_id)
) ENGINE=InnoDB;

-- One row per login. The role decides what the login may do. The login token will
-- carry patient_id (PATIENT) or pharmacy_id (PHARMACY) from this row, never from a request.
CREATE TABLE app_users (
    user_id        CHAR(36)     NOT NULL PRIMARY KEY,
    email          VARCHAR(255) NOT NULL UNIQUE,
    -- BCrypt hash. The real password is never stored.
    password_hash  VARCHAR(100) NOT NULL,
    role           ENUM('PATIENT','PHARMACY','ADMIN') NOT NULL,
    -- PATIENT logins point at a row in patients (same database, so a real FK).
    patient_id     CHAR(36)     NULL,
    -- PHARMACY logins point at a pharmacy in pharmacy-service (other database, so no FK).
    pharmacy_id    CHAR(36)     NULL,
    is_active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_appusers_patient FOREIGN KEY (patient_id) REFERENCES patients(patient_id),
    -- Each role carries exactly the id it needs: PATIENT a patient, PHARMACY a pharmacy, ADMIN neither.
    CONSTRAINT chk_appusers_role_link CHECK (
        (role = 'PATIENT'  AND patient_id IS NOT NULL AND pharmacy_id IS NULL) OR
        (role = 'PHARMACY' AND pharmacy_id IS NOT NULL AND patient_id IS NULL) OR
        (role = 'ADMIN'    AND patient_id IS NULL AND pharmacy_id IS NULL)
    )
) ENGINE=InnoDB;
