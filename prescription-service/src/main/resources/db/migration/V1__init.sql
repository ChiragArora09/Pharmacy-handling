-- prescription-service: final schema (Step 2).
-- Tables: medications, prescribers, prescriptions, processed_events.
-- A reference to another service's data is a plain column with no foreign key,
-- because each service owns its own database.

CREATE TABLE medications (
    medication_id    BIGINT AUTO_INCREMENT PRIMARY KEY,
    ndc_code         VARCHAR(20)  NOT NULL UNIQUE,
    -- The product name on the package, brand or generic, for example "Lipitor".
    name             VARCHAR(255) NOT NULL,
    -- The drug itself, for example "atorvastatin". A brand and a generic product share it.
    generic_name     VARCHAR(255) NOT NULL,
    strength         VARCHAR(50)  NOT NULL,
    form             VARCHAR(50)  NOT NULL,
    -- Controlled drugs show "Call the pharmacy first" in search.
    is_controlled    BOOLEAN      NOT NULL DEFAULT FALSE,
    -- The drug key. The database builds it from generic name, strength and form, so there is
    -- one definition for every service: lowercase, spaces in the name and form become "-",
    -- spaces in the strength are removed. Example: atorvastatin:20mg:tablet
    -- Several medications (brand, generic, package sizes) can share one key on purpose:
    -- stock and search work on the drug, not on the package.
    drug_key         VARCHAR(400) GENERATED ALWAYS AS (
                         CONCAT(REPLACE(LOWER(generic_name), ' ', '-'), ':',
                                REPLACE(LOWER(strength), ' ', ''), ':',
                                REPLACE(LOWER(form), ' ', '-'))
                     ) STORED,
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE INDEX idx_medications_drug_key ON medications(drug_key);

CREATE TABLE prescribers (
    prescriber_id    BIGINT AUTO_INCREMENT PRIMARY KEY,
    npi_number       VARCHAR(20)  NOT NULL UNIQUE,
    first_name       VARCHAR(100) NOT NULL,
    last_name        VARCHAR(100) NOT NULL,
    phone            VARCHAR(20),
    fax              VARCHAR(20),
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE prescriptions (
    prescription_id       CHAR(36)      NOT NULL PRIMARY KEY,
    -- Other services' data: plain columns, no FK.
    patient_id            CHAR(36)      NOT NULL,
    pharmacy_id           CHAR(36)      NOT NULL,
    -- Same database: real FKs (below).
    medication_id         BIGINT        NOT NULL,
    prescriber_id         BIGINT        NOT NULL,
    rx_number             VARCHAR(50)   NOT NULL UNIQUE,
    quantity_prescribed   DECIMAL(10,2) NOT NULL,
    days_supply           INT           NOT NULL,
    -- Refills after the original fill. 3 refills allow 4 fills in total.
    refills_authorized    INT           NOT NULL DEFAULT 0,
    refills_remaining     INT           NOT NULL DEFAULT 0,
    last_filled_date      DATE,
    next_refill_due_date  DATE,
    -- Set while a refill is open at the pharmacy, so the daily scan skips this prescription.
    -- Cleared again if the fill fails.
    refill_requested_at   DATE,
    status                ENUM('ACTIVE','EXPIRED','CANCELLED','COMPLETED') NOT NULL DEFAULT 'ACTIVE',
    written_date          DATE          NOT NULL,
    expiration_date       DATE,
    created_at            TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at            TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_prescription_medication FOREIGN KEY (medication_id) REFERENCES medications(medication_id),
    CONSTRAINT fk_prescription_prescriber FOREIGN KEY (prescriber_id) REFERENCES prescribers(prescriber_id),
    -- The database refuses counts that cannot be true, so a counting bug shows up at once.
    CONSTRAINT chk_rx_days_supply CHECK (days_supply > 0),
    CONSTRAINT chk_rx_refills CHECK (refills_remaining >= 0 AND refills_remaining <= refills_authorized)
) ENGINE=InnoDB;

-- The query refill-scheduler-service runs on every scan: active prescriptions whose
-- next refill date is coming up. This index makes it a seek, not a full scan.
CREATE INDEX idx_prescriptions_status_due ON prescriptions(status, next_refill_due_date);
CREATE INDEX idx_prescriptions_patient ON prescriptions(patient_id);

-- Ids of the events this service has already handled. A replayed event is found here
-- and ignored, so one pickup can never be counted twice.
CREATE TABLE processed_events (
    event_id      CHAR(36)   NOT NULL PRIMARY KEY,
    processed_at  TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;
