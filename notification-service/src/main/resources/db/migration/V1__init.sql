-- notification-service: final schema (Step 2).
-- Tables: notification_templates, notification_log.
-- A reference to another service's data is a plain column with no foreign key,
-- because each service owns its own database.

CREATE TABLE notification_templates (
    template_id      BIGINT AUTO_INCREMENT PRIMARY KEY,
    template_code    VARCHAR(50)  NOT NULL UNIQUE,
    channel          ENUM('EMAIL','SMS') NOT NULL,
    subject          VARCHAR(255),
    body_template    TEXT         NOT NULL,
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- One row for every message the service decided on, sent or not.
CREATE TABLE notification_log (
    notification_id   CHAR(36)     NOT NULL PRIMARY KEY,
    -- Other services' data: plain columns, no FK.
    patient_id        CHAR(36)     NOT NULL,
    prescription_id   CHAR(36)     NOT NULL,
    -- Kept as a plain copy of the code used, so the log shows what was really sent
    -- even if the template is edited later. The FK only guarantees the code existed.
    template_code     VARCHAR(50)  NOT NULL,
    -- Empty only for SKIPPED rows: the patient had no usable contact, so there was
    -- no channel or address to record.
    channel           ENUM('EMAIL','SMS') NULL,
    recipient         VARCHAR(255) NULL,
    status            ENUM('SENT','FAILED','QUEUED','SKIPPED') NOT NULL DEFAULT 'QUEUED',
    -- Stops repeats. Built from message type, prescription, due date or fill, stage and
    -- channel. The unique index refuses a second row with the same key, so a scan that
    -- runs twice, or Kafka delivering a message twice, sends only one message.
    dedupe_key        VARCHAR(255) NOT NULL,
    sent_at           TIMESTAMP    NULL,
    error_message     VARCHAR(500),
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notiflog_template FOREIGN KEY (template_code) REFERENCES notification_templates(template_code),
    CONSTRAINT uq_notiflog_dedupe UNIQUE (dedupe_key),
    CONSTRAINT chk_notiflog_contact CHECK (status = 'SKIPPED' OR (channel IS NOT NULL AND recipient IS NOT NULL))
) ENGINE=InnoDB;

CREATE INDEX idx_notiflog_patient ON notification_log(patient_id);
CREATE INDEX idx_notiflog_status ON notification_log(status);
