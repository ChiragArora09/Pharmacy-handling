-- Check of the starting data (Steps 2 to 3B). Run it in the MySQL Command Line Client:
--     source C:/dev/prescription-refill-system/check-seed.sql
-- Every line of the answer must say OK in the last column.
-- Run it right after the services start, before you add your own data in Swagger or the app.
-- If you get an error such as "Table ... doesn't exist", a service has not been started yet:
-- start it, wait for "Started ...", and run this file again.

SELECT check_name, found, expected, IF(found = expected, 'OK', 'WRONG') AS result
FROM (
    SELECT 'patient_db: migrations applied' AS check_name, (SELECT COUNT(*) FROM patient_db.flyway_schema_history WHERE success = 1) AS found, 4 AS expected
    UNION ALL SELECT 'prescription_db: migrations applied', (SELECT COUNT(*) FROM prescription_db.flyway_schema_history WHERE success = 1), 3
    UNION ALL SELECT 'pharmacy_db: migrations applied', (SELECT COUNT(*) FROM pharmacy_db.flyway_schema_history WHERE success = 1), 3
    UNION ALL SELECT 'notification_db: migrations applied', (SELECT COUNT(*) FROM notification_db.flyway_schema_history WHERE success = 1), 3
    UNION ALL SELECT 'scheduler_db: migrations applied', (SELECT COUNT(*) FROM scheduler_db.flyway_schema_history WHERE success = 1), 1
    UNION ALL SELECT 'demo patient is Rohan Mehta', (SELECT COUNT(*) FROM patient_db.patients WHERE patient_id = '20000000-0000-4000-8000-000000000001' AND email = 'rohan.mehta@demo.test'), 1
    UNION ALL SELECT 'patient_db.notification_preferences (demo patient)', (SELECT COUNT(*) FROM patient_db.notification_preferences WHERE patient_id = '20000000-0000-4000-8000-000000000001'), 1
    UNION ALL SELECT 'demo logins with the new emails', (SELECT COUNT(*) FROM patient_db.app_users WHERE email IN ('rohan.mehta@demo.test', 'meera.kulkarni@demo.test', 'suresh.gowda@demo.test', 'anita.desai@demo.test')), 4
    UNION ALL SELECT 'old Step 2 logins left over', (SELECT COUNT(*) FROM patient_db.app_users WHERE email IN ('patient@demo.test', 'pharmacy.boston@demo.test', 'pharmacy.chicago@demo.test', 'operator@demo.test')), 0
    UNION ALL SELECT 'prescription_db.medications (catalogue)', (SELECT COUNT(*) FROM prescription_db.medications WHERE product_code BETWEEN 'IN-MED-0001' AND 'IN-MED-0017'), 17
    UNION ALL SELECT 'prescription_db: distinct drug keys', (SELECT COUNT(DISTINCT drug_key) FROM prescription_db.medications WHERE product_code BETWEEN 'IN-MED-0001' AND 'IN-MED-0017'), 16
    UNION ALL SELECT 'old Step 2 medications left over', (SELECT COUNT(*) FROM prescription_db.medications WHERE product_code LIKE '99999-%'), 0
    UNION ALL SELECT 'prescription_db.prescribers (doctors)', (SELECT COUNT(*) FROM prescription_db.prescribers WHERE registration_number IN ('MMC/2009/10101', 'DMC/2011/20202', 'KMC/2007/30303', 'TNMC/2012/40404', 'TSMC/2010/50505', 'MMC/2015/10206')), 6
    UNION ALL SELECT 'pharmacy_db.pharmacies', (SELECT COUNT(*) FROM pharmacy_db.pharmacies p WHERE p.pharmacy_id BETWEEN '10000000-0000-4000-8000-000000000001' AND '10000000-0000-4000-8000-000000000013'), 13
    UNION ALL SELECT 'pharmacies in India (6-digit PIN, Asia/Kolkata)', (SELECT COUNT(*) FROM pharmacy_db.pharmacies p WHERE p.pharmacy_id BETWEEN '10000000-0000-4000-8000-000000000001' AND '10000000-0000-4000-8000-000000000013' AND p.pin_code REGEXP '^[0-9]{6}$' AND p.time_zone = 'Asia/Kolkata'), 13
    UNION ALL SELECT 'pharmacy_db.pharmacy_hours', (SELECT COUNT(*) FROM pharmacy_db.pharmacy_hours h JOIN pharmacy_db.pharmacies p ON p.pharmacy_id = h.pharmacy_id WHERE p.pharmacy_id BETWEEN '10000000-0000-4000-8000-000000000001' AND '10000000-0000-4000-8000-000000000013'), 67
    UNION ALL SELECT 'pharmacy_db.pharmacy_stock', (SELECT COUNT(*) FROM pharmacy_db.pharmacy_stock s JOIN pharmacy_db.pharmacies p ON p.pharmacy_id = s.pharmacy_id WHERE p.pharmacy_id BETWEEN '10000000-0000-4000-8000-000000000001' AND '10000000-0000-4000-8000-000000000013'), 76
    UNION ALL SELECT 'notification_db.notification_templates', (SELECT COUNT(*) FROM notification_db.notification_templates), 5
    UNION ALL SELECT 'templates greeting with Namaste', (SELECT COUNT(*) FROM notification_db.notification_templates WHERE body_template LIKE 'Namaste %'), 5
    UNION ALL SELECT 'pharmacy logins that point at a real pharmacy', (SELECT COUNT(*) FROM patient_db.app_users u JOIN pharmacy_db.pharmacies p ON p.pharmacy_id = u.pharmacy_id WHERE u.role = 'PHARMACY'), 2
    UNION ALL SELECT 'demo patient''s home pharmacy exists', (SELECT COUNT(*) FROM patient_db.patients pa JOIN pharmacy_db.pharmacies p ON p.pharmacy_id = pa.preferred_pharmacy_id WHERE pa.patient_id = '20000000-0000-4000-8000-000000000001'), 1
    UNION ALL SELECT 'stock rows whose drug is not in the medication list', (SELECT COUNT(*) FROM pharmacy_db.pharmacy_stock s JOIN pharmacy_db.pharmacies p ON p.pharmacy_id = s.pharmacy_id WHERE p.pharmacy_id BETWEEN '10000000-0000-4000-8000-000000000001' AND '10000000-0000-4000-8000-000000000013' AND NOT EXISTS (SELECT 1 FROM prescription_db.medications m WHERE m.drug_key = s.drug_key)), 0
    UNION ALL SELECT 'pharmacies with no hours that are not 24-hour', (SELECT COUNT(*) FROM pharmacy_db.pharmacies p WHERE p.pharmacy_id BETWEEN '10000000-0000-4000-8000-000000000001' AND '10000000-0000-4000-8000-000000000013' AND p.is_24_hours = FALSE AND NOT EXISTS (SELECT 1 FROM pharmacy_db.pharmacy_hours h WHERE h.pharmacy_id = p.pharmacy_id)), 0
) AS checks;
