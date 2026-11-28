-- patient-service starting data (Step 2). Synthetic data only: no real people.
--
-- DEMO LOGINS. All four use the password  Demo@12345
-- (the database stores only the BCrypt hashes you see below, never the password).
--
--   email                        role      what it is
--   patient@demo.test            PATIENT   Alex Morgan, the demo patient (home pharmacy: Beacon Street Pharmacy, Boston)
--   pharmacy.boston@demo.test    PHARMACY  staff at Beacon Street Pharmacy, Boston
--   pharmacy.chicago@demo.test   PHARMACY  staff at Loop Pharmacy, Chicago
--   operator@demo.test           ADMIN     the operator
--
-- Write these down: you use them from Step 3 on. They are for local demos only.
--
-- The ids are fixed on purpose. The two pharmacy ids are the same ones pharmacy-service
-- seeds in its own V2__seed.sql, so each pharmacy login points at a real pharmacy.

INSERT INTO patients (patient_id, first_name, last_name, date_of_birth, email, phone, preferred_pharmacy_id)
VALUES ('20000000-0000-4000-8000-000000000001', 'Alex', 'Morgan', '1985-04-12', 'patient@demo.test', '617-555-0150', '10000000-0000-4000-8000-000000000001');

-- The demo patient wants reminders by email, 3 days before a refill is due.
INSERT INTO notification_preferences (patient_id, channel, enabled, reminder_days_before)
VALUES ('20000000-0000-4000-8000-000000000001', 'EMAIL', TRUE, 3);

INSERT INTO app_users (user_id, email, password_hash, role, patient_id, pharmacy_id)
VALUES
    ('30000000-0000-4000-8000-000000000001', 'patient@demo.test', '$2b$10$NnBleheP5wUVWJrrtZwE7OQMhWa2yM6IG.fFCt.7j14iZ4hcP.ygi', 'PATIENT', '20000000-0000-4000-8000-000000000001', NULL),
    ('30000000-0000-4000-8000-000000000002', 'pharmacy.boston@demo.test', '$2b$10$ZduQ9/K1MYOPpmeJa0qN9uBsEhCAebco3w2ss/4f0AJn6gVR.Lz7C', 'PHARMACY', NULL, '10000000-0000-4000-8000-000000000001'),
    ('30000000-0000-4000-8000-000000000003', 'pharmacy.chicago@demo.test', '$2b$10$qvxdGVhPB.XWxWxycNg2QeoAK0di.iaB5eoJP.Fc./t61KbMhs9n2', 'PHARMACY', NULL, '10000000-0000-4000-8000-000000000007'),
    ('30000000-0000-4000-8000-000000000004', 'operator@demo.test', '$2b$10$hmtiHOsaimel0ZQD90WxGulucOTsrIKHJXJit5.jH5SiIEJRT5OZa', 'ADMIN', NULL, NULL);
