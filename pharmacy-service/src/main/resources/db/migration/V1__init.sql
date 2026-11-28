-- pharmacy-service: final schema (Step 2).
-- Tables: pharmacies, pharmacy_hours, pharmacy_stock, fill_records, fill_status_history, outbox_events.
-- A reference to another service's data is a plain column with no foreign key,
-- because each service owns its own database.

CREATE TABLE pharmacies (
    pharmacy_id      CHAR(36)      NOT NULL PRIMARY KEY,
    name             VARCHAR(255)  NOT NULL,
    ncpdp_id         VARCHAR(20)   NOT NULL UNIQUE,
    address_line1    VARCHAR(255)  NOT NULL,
    address_line2    VARCHAR(255),
    city             VARCHAR(100)  NOT NULL,
    state            VARCHAR(2)    NOT NULL,
    zip              VARCHAR(10)   NOT NULL,
    phone            VARCHAR(20),
    -- Where the pharmacy is. Travel search measures distance from here.
    latitude         DECIMAL(9,6)  NOT NULL,
    longitude        DECIMAL(9,6)  NOT NULL,
    -- The pharmacy's own time zone, for example America/Chicago. "Open now" is worked out in it.
    time_zone        VARCHAR(50)   NOT NULL,
    -- Pharmacies that never close have no rows in pharmacy_hours.
    is_24_hours      BOOLEAN       NOT NULL DEFAULT FALSE,
    is_active        BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT chk_pharmacy_latitude  CHECK (latitude  BETWEEN -90  AND 90),
    CONSTRAINT chk_pharmacy_longitude CHECK (longitude BETWEEN -180 AND 180)
) ENGINE=InnoDB;

-- Weekly opening hours, one row per open day. A day with no row means closed that day.
CREATE TABLE pharmacy_hours (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    pharmacy_id    CHAR(36)     NOT NULL,
    day_of_week    ENUM('MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY') NOT NULL,
    opens_at       TIME         NOT NULL,
    closes_at      TIME         NOT NULL,
    CONSTRAINT fk_hours_pharmacy FOREIGN KEY (pharmacy_id) REFERENCES pharmacies(pharmacy_id),
    CONSTRAINT uq_hours_pharmacy_day UNIQUE (pharmacy_id, day_of_week),
    CONSTRAINT chk_hours_order CHECK (closes_at > opens_at)
) ENGINE=InnoDB;

-- What each pharmacy says about each drug: one row per pharmacy and drug.
-- A pharmacy that never published a drug has no row, and is not listed in search for it.
CREATE TABLE pharmacy_stock (
    stock_id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    pharmacy_id    CHAR(36)     NOT NULL,
    -- The drug key built by prescription-service (generic name, strength, form).
    -- It points into that service's data, so there is no FK.
    drug_key       VARCHAR(400) NOT NULL,
    stock_status   ENUM('IN_STOCK','LOW','OUT') NOT NULL,
    -- Goes up by one on every change. A stale update is refused with 409, and
    -- availability-service ignores any event that is not newer than the one it holds.
    version        BIGINT       NOT NULL DEFAULT 0,
    -- When the pharmacy last set this status. Search shows it as "last confirmed".
    updated_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_stock_pharmacy FOREIGN KEY (pharmacy_id) REFERENCES pharmacies(pharmacy_id),
    CONSTRAINT uq_stock_pharmacy_drug UNIQUE (pharmacy_id, drug_key)
) ENGINE=InnoDB;

CREATE TABLE fill_records (
    fill_record_id   CHAR(36)     NOT NULL PRIMARY KEY,
    -- Other services' data: plain columns, no FK.
    prescription_id  CHAR(36)     NOT NULL,
    patient_id       CHAR(36)     NOT NULL,
    -- Copied from the prescription when the fill is requested, so events can name the drug.
    medication_name  VARCHAR(255) NOT NULL,
    -- Same database: real FK (below).
    pharmacy_id      CHAR(36)     NOT NULL,
    -- Sent by the app with each refill request. Unique per patient, so a double tap or a
    -- retry finds the first fill instead of creating a second one.
    idempotency_key  VARCHAR(64)  NOT NULL,
    fill_status      ENUM('PENDING','IN_PROGRESS','READY_FOR_PICKUP','PICKED_UP','OUT_OF_STOCK','FAILED') NOT NULL DEFAULT 'PENDING',
    requested_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    filled_at        TIMESTAMP    NULL,
    picked_up_at     TIMESTAMP    NULL,
    notes            VARCHAR(500),
    -- Goes up by one on every change. Two people changing the same fill at once cannot
    -- overwrite each other: the second one gets a 409.
    version          BIGINT       NOT NULL DEFAULT 0,
    -- The "open flag". It holds the prescription id while the fill is open (PENDING,
    -- IN_PROGRESS, READY_FOR_PICKUP, OUT_OF_STOCK) and NULL once it is closed (PICKED_UP,
    -- FAILED). MySQL lets many rows hold NULL in a unique index, so the index below allows
    -- many closed fills but only ONE open fill per prescription. MySQL fills it in by itself.
    open_prescription_id CHAR(36) GENERATED ALWAYS AS (
        CASE WHEN fill_status IN ('PENDING','IN_PROGRESS','READY_FOR_PICKUP','OUT_OF_STOCK')
             THEN prescription_id END
    ) STORED,
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    -- For the pharmacy console queue. It also serves as the index for the pharmacy FK.
    INDEX idx_fillrecords_pharmacy_status (pharmacy_id, fill_status),
    CONSTRAINT fk_fillrecord_pharmacy FOREIGN KEY (pharmacy_id) REFERENCES pharmacies(pharmacy_id),
    CONSTRAINT uq_fill_patient_idempotency UNIQUE (patient_id, idempotency_key),
    CONSTRAINT uq_fill_one_open_per_prescription UNIQUE (open_prescription_id)
) ENGINE=InnoDB;

CREATE INDEX idx_fillrecords_prescription ON fill_records(prescription_id);
-- For the daily job that fails fills left open too long.
CREATE INDEX idx_fillrecords_status_updated ON fill_records(fill_status, updated_at);

-- Append-only: one row for every status change of a fill. Rows are never updated or deleted.
CREATE TABLE fill_status_history (
    history_id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    fill_record_id   CHAR(36)     NOT NULL,
    -- NULL on the first row, written when the fill is created.
    from_status      ENUM('PENDING','IN_PROGRESS','READY_FOR_PICKUP','PICKED_UP','OUT_OF_STOCK','FAILED') NULL,
    to_status        ENUM('PENDING','IN_PROGRESS','READY_FOR_PICKUP','PICKED_UP','OUT_OF_STOCK','FAILED') NOT NULL,
    -- Who made the change: a login email, or "system" for the daily job.
    changed_by       VARCHAR(255),
    note             VARCHAR(500),
    changed_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_history_fill (fill_record_id, history_id),
    CONSTRAINT fk_history_fill FOREIGN KEY (fill_record_id) REFERENCES fill_records(fill_record_id)
) ENGINE=InnoDB;

-- Events waiting to go to Kafka. A change and its event are saved in one transaction,
-- so a crash cannot lose an event. A relay publishes the rows and sets sent_at.
CREATE TABLE outbox_events (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    -- The same id is inside the payload. Consumers use it to spot repeats.
    event_id     CHAR(36)      NOT NULL UNIQUE,
    topic        VARCHAR(100)  NOT NULL,
    -- Events with the same key stay in order: the prescription id for fills,
    -- pharmacy id plus drug key for stock.
    message_key  VARCHAR(500)  NOT NULL,
    -- The whole event as JSON, including its event id, type, version and time.
    payload      TEXT          NOT NULL,
    created_at   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- NULL until the relay has published the event.
    sent_at      TIMESTAMP     NULL,
    INDEX idx_outbox_unsent (sent_at, id)
) ENGINE=InnoDB;
