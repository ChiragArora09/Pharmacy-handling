-- notification-service (Step 4): keep the words that were sent, so the patient's history can show them
-- even if a template is edited later. Old rows (none in normal use) stay empty.
ALTER TABLE notification_log
    ADD COLUMN subject VARCHAR(255) NULL,
    ADD COLUMN message VARCHAR(1000) NULL;
