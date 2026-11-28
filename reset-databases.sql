-- Step 2: delete the five project databases and create them again, empty.
-- Why: Flyway refuses to start if an already-applied migration file was edited,
-- and Step 2 rewrites V1 once. After this, every schema change is a new numbered file.
-- Only these five databases are touched. Their data is lost, which is fine for now.
-- Stop all five services before you run it.

DROP DATABASE IF EXISTS patient_db;
DROP DATABASE IF EXISTS prescription_db;
DROP DATABASE IF EXISTS pharmacy_db;
DROP DATABASE IF EXISTS scheduler_db;
DROP DATABASE IF EXISTS notification_db;

CREATE DATABASE patient_db      CHARACTER SET utf8mb4;
CREATE DATABASE prescription_db CHARACTER SET utf8mb4;
CREATE DATABASE pharmacy_db     CHARACTER SET utf8mb4;
CREATE DATABASE scheduler_db    CHARACTER SET utf8mb4;
CREATE DATABASE notification_db CHARACTER SET utf8mb4;

SHOW DATABASES;
