-- Step 1: create the five empty databases, one per service.
-- Safe to run more than once. You create no tables:
-- each service builds its own tables the first time it starts.

CREATE DATABASE IF NOT EXISTS patient_db      CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS prescription_db CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS pharmacy_db     CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS scheduler_db    CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS notification_db CHARACTER SET utf8mb4;

SHOW DATABASES;
