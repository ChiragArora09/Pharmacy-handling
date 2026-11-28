-- patient-service (Step 3A): the demo data becomes Indian.
-- The Step 2 demo patient and logins are UPDATED IN PLACE (same ids), so nothing else changes.
-- Synthetic data only: no real people. The phone number is invented.
--
-- DEMO LOGINS. All four use the same password as before:  Demo@12345
-- (the BCrypt hashes in V2__seed.sql still apply, so the password is unchanged).
--
--   email                        role      what it is
--   rohan.mehta@demo.test        PATIENT   Rohan Mehta, the demo patient (home pharmacy: Sai Krupa Chemists & Druggists, Mumbai)
--   meera.kulkarni@demo.test     PHARMACY  Meera Kulkarni, pharmacist at Sai Krupa Chemists & Druggists, Mumbai
--   suresh.gowda@demo.test       PHARMACY  Suresh Gowda, pharmacist at Namma Medicals, Bengaluru
--   anita.desai@demo.test        ADMIN     Anita Desai, the operator
--
-- The old logins (patient@demo.test and the others) no longer exist after this migration.

UPDATE patients
SET first_name = 'Rohan', last_name = 'Mehta', date_of_birth = '1988-07-15', email = 'rohan.mehta@demo.test', phone = '+91 00000 00150'
WHERE patient_id = '20000000-0000-4000-8000-000000000001';

UPDATE app_users SET email = 'rohan.mehta@demo.test' WHERE user_id = '30000000-0000-4000-8000-000000000001';
UPDATE app_users SET email = 'meera.kulkarni@demo.test' WHERE user_id = '30000000-0000-4000-8000-000000000002';
UPDATE app_users SET email = 'suresh.gowda@demo.test' WHERE user_id = '30000000-0000-4000-8000-000000000003';
UPDATE app_users SET email = 'anita.desai@demo.test' WHERE user_id = '30000000-0000-4000-8000-000000000004';
