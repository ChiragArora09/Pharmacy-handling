-- Deliberately the smallest schema in the system. This service's real job --
-- querying prescription-service and publishing Kafka events -- doesn't need
-- persistence. This table exists purely so ops can answer "when did the scan
-- last run, and what did it find" without grepping logs.
CREATE TABLE scheduler_runs (
    run_id                 CHAR(36)     NOT NULL PRIMARY KEY,
    run_started_at         TIMESTAMP    NOT NULL,
    run_completed_at       TIMESTAMP    NULL,
    prescriptions_scanned  INT          NOT NULL DEFAULT 0,
    refills_flagged        INT          NOT NULL DEFAULT 0,
    status                 ENUM('SUCCESS','FAILED','PARTIAL') NOT NULL DEFAULT 'SUCCESS',
    error_message          VARCHAR(1000),
    created_at             TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE INDEX idx_schedulerruns_started ON scheduler_runs(run_started_at);
