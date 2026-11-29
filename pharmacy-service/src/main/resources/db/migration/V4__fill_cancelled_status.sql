-- A patient can cancel a refill request that the pharmacy has not started yet.
-- CANCELLED is a final status, and it is not "open", so the one-open-fill rule is unchanged.
ALTER TABLE fill_records
    MODIFY COLUMN fill_status ENUM('PENDING','IN_PROGRESS','READY_FOR_PICKUP','PICKED_UP','OUT_OF_STOCK','FAILED','CANCELLED')
        NOT NULL DEFAULT 'PENDING';

ALTER TABLE fill_status_history
    MODIFY COLUMN from_status ENUM('PENDING','IN_PROGRESS','READY_FOR_PICKUP','PICKED_UP','OUT_OF_STOCK','FAILED','CANCELLED') NULL;

ALTER TABLE fill_status_history
    MODIFY COLUMN to_status ENUM('PENDING','IN_PROGRESS','READY_FOR_PICKUP','PICKED_UP','OUT_OF_STOCK','FAILED','CANCELLED') NOT NULL;
