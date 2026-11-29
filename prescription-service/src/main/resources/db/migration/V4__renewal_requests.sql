-- A patient whose prescription has no refills left (or has expired) can ask the pharmacy for a renewal.
-- The pharmacy approves (which writes a new prescription) or declines.
-- One pending request per prescription, enforced by the database, like the one-open-fill rule.

CREATE TABLE renewal_requests (
    renewal_id           CHAR(36)     NOT NULL PRIMARY KEY,
    prescription_id      CHAR(36)     NOT NULL,
    -- Copied from the prescription, so the pharmacy queue and the patient's list need no join.
    patient_id           CHAR(36)     NOT NULL,
    pharmacy_id          CHAR(36)     NOT NULL,
    status               ENUM('PENDING','APPROVED','DECLINED','CANCELLED') NOT NULL DEFAULT 'PENDING',
    patient_note         VARCHAR(500),
    decision_note        VARCHAR(500),
    -- The prescription written when the request is approved.
    new_prescription_id  CHAR(36)     NULL,
    requested_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    decided_at           TIMESTAMP    NULL,
    decided_by           VARCHAR(100) NULL,
    -- Goes up by one on every change, so two people deciding at once cannot both win (the API answers 409).
    version              BIGINT       NOT NULL DEFAULT 0,
    -- Holds the prescription id while the request is PENDING and NULL after. MySQL allows many NULLs in a
    -- unique index, so there can be many finished requests but only ONE pending request per prescription.
    open_prescription_id CHAR(36) GENERATED ALWAYS AS (
        CASE WHEN status = 'PENDING' THEN prescription_id END
    ) STORED,
    CONSTRAINT fk_renewal_prescription     FOREIGN KEY (prescription_id)     REFERENCES prescriptions(prescription_id),
    CONSTRAINT fk_renewal_new_prescription FOREIGN KEY (new_prescription_id) REFERENCES prescriptions(prescription_id),
    CONSTRAINT uq_renewal_one_pending_per_prescription UNIQUE (open_prescription_id)
) ENGINE=InnoDB;

-- The patient's list, newest first.
CREATE INDEX idx_renewals_patient ON renewal_requests(patient_id, requested_at);
-- The pharmacy queue.
CREATE INDEX idx_renewals_pharmacy_status ON renewal_requests(pharmacy_id, status, requested_at);
