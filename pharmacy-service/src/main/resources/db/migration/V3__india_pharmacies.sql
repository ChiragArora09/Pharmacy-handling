-- pharmacy-service (Step 3A): Indian pharmacies. The Step 2 pharmacies are UPDATED IN PLACE
-- (same ids, so the demo logins and the demo patient still point at the right ones).
-- Synthetic data only: the shops, buildings and phone numbers are invented. The localities and
-- PIN codes are real places. Phone numbers start +91 00000 so that they can never ring a real person.
--
-- US-only fields are replaced, because this application is for India:
--   pharmacies.ncpdp_id  ->  drug_licence_no   (the pharmacy's drug licence number)
--   pharmacies.zip       ->  pin_code
--   pharmacies.state     now holds the full state name (up to 50 letters)
--
-- 13 pharmacies in 5 cities, so the traveler search has somewhere to look:
--   Mumbai x3, New Delhi x3, Bengaluru x3, Chennai x2, Hyderabad x2. Three are open 24 hours.
-- Opening hours (local time, Asia/Kolkata):
--   A: Mon-Sat 09:00-22:00, Sun 10:00-20:00
--   B: Mon-Sat 09:30-21:00, Sun closed
-- Starting stock for 7 drugs (same pattern as Step 2). Statuses are IN_STOCK, LOW, OUT.
-- A drug a pharmacy never published has no row. Stock rows are stamped with the time this
-- migration runs, so a day later they show as "unconfirmed" until a pharmacy sets them again.
--
-- Demo path for Step 6: search from Bengaluru (MG Road, 12.9756, 77.6068). Namma Medicals is nearest,
-- then Indiranagar Care Pharmacy. Log in as suresh.gowda@demo.test (Namma Medicals), mark a drug OUT,
-- and search again. A patient from Mumbai (Rohan Mehta) is the traveler.
-- The ids are fixed on purpose: patient-service seeds logins that point at pharmacy 01 and 07.

ALTER TABLE pharmacies RENAME COLUMN ncpdp_id TO drug_licence_no;
ALTER TABLE pharmacies RENAME INDEX ncpdp_id TO uq_pharmacies_drug_licence_no;
ALTER TABLE pharmacies RENAME COLUMN zip TO pin_code;
ALTER TABLE pharmacies MODIFY COLUMN state VARCHAR(50) NOT NULL;

UPDATE pharmacies SET name = 'Sai Krupa Chemists & Druggists', drug_licence_no = 'MH-LIC-0001', address_line1 = 'Shop 4, Silver Arcade, Linking Road', address_line2 = 'Bandra West', city = 'Mumbai', state = 'Maharashtra', pin_code = '400050', phone = '+91 00000 00101', latitude = 19.062000, longitude = 72.834000, time_zone = 'Asia/Kolkata', is_24_hours = FALSE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000001';
UPDATE pharmacies SET name = 'Jeevan Jyoti 24x7 Pharmacy', drug_licence_no = 'MH-LIC-0002', address_line1 = 'Ground Floor, Kamal Plaza, S.V. Road', address_line2 = 'Andheri West', city = 'Mumbai', state = 'Maharashtra', pin_code = '400053', phone = '+91 00000 00102', latitude = 19.119700, longitude = 72.846800, time_zone = 'Asia/Kolkata', is_24_hours = TRUE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000002';
UPDATE pharmacies SET name = 'Shree Ganesh Medical Hall', drug_licence_no = 'MH-LIC-0003', address_line1 = 'Shop 7, Ranade Road', address_line2 = 'Dadar West', city = 'Mumbai', state = 'Maharashtra', pin_code = '400028', phone = '+91 00000 00103', latitude = 19.017800, longitude = 72.842000, time_zone = 'Asia/Kolkata', is_24_hours = FALSE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000003';
UPDATE pharmacies SET name = 'Connaught Medical Hall', drug_licence_no = 'DL-LIC-0004', address_line1 = 'Shop 21, Inner Circle', address_line2 = 'Connaught Place', city = 'New Delhi', state = 'Delhi', pin_code = '110001', phone = '+91 00000 00104', latitude = 28.631500, longitude = 77.216700, time_zone = 'Asia/Kolkata', is_24_hours = FALSE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000004';
UPDATE pharmacies SET name = 'Saket Wellness Chemist', drug_licence_no = 'DL-LIC-0005', address_line1 = 'Shop 3, Press Enclave Road', address_line2 = 'Saket', city = 'New Delhi', state = 'Delhi', pin_code = '110017', phone = '+91 00000 00105', latitude = 28.524500, longitude = 77.206600, time_zone = 'Asia/Kolkata', is_24_hours = FALSE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000005';
UPDATE pharmacies SET name = 'Karol Bagh 24x7 Medicos', drug_licence_no = 'DL-LIC-0006', address_line1 = '12, Ajmal Khan Road', address_line2 = 'Karol Bagh', city = 'New Delhi', state = 'Delhi', pin_code = '110005', phone = '+91 00000 00106', latitude = 28.651900, longitude = 77.190900, time_zone = 'Asia/Kolkata', is_24_hours = TRUE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000006';
UPDATE pharmacies SET name = 'Namma Medicals', drug_licence_no = 'KA-LIC-0007', address_line1 = 'Shop 9, Brigade Road', address_line2 = 'Ashok Nagar', city = 'Bengaluru', state = 'Karnataka', pin_code = '560001', phone = '+91 00000 00107', latitude = 12.971900, longitude = 77.607000, time_zone = 'Asia/Kolkata', is_24_hours = FALSE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000007';
UPDATE pharmacies SET name = 'Indiranagar Care Pharmacy', drug_licence_no = 'KA-LIC-0008', address_line1 = 'Shop 15, 100 Feet Road', address_line2 = 'Indiranagar', city = 'Bengaluru', state = 'Karnataka', pin_code = '560038', phone = '+91 00000 00108', latitude = 12.978400, longitude = 77.640800, time_zone = 'Asia/Kolkata', is_24_hours = FALSE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000008';
UPDATE pharmacies SET name = 'Jayanagar Medical Hall', drug_licence_no = 'KA-LIC-0009', address_line1 = 'Shop 2, 11th Main Road, 4th Block', address_line2 = 'Jayanagar', city = 'Bengaluru', state = 'Karnataka', pin_code = '560011', phone = '+91 00000 00109', latitude = 12.925000, longitude = 77.593800, time_zone = 'Asia/Kolkata', is_24_hours = FALSE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000009';
UPDATE pharmacies SET name = 'Sri Murugan Medicals', drug_licence_no = 'TN-LIC-0010', address_line1 = 'Shop 18, Usman Road', address_line2 = 'T. Nagar', city = 'Chennai', state = 'Tamil Nadu', pin_code = '600017', phone = '+91 00000 00110', latitude = 13.041800, longitude = 80.234100, time_zone = 'Asia/Kolkata', is_24_hours = FALSE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000010';
UPDATE pharmacies SET name = 'Adyar Health Pharmacy', drug_licence_no = 'TN-LIC-0011', address_line1 = 'Shop 6, Lattice Bridge Road', address_line2 = 'Adyar', city = 'Chennai', state = 'Tamil Nadu', pin_code = '600020', phone = '+91 00000 00111', latitude = 13.001200, longitude = 80.256500, time_zone = 'Asia/Kolkata', is_24_hours = FALSE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000011';
UPDATE pharmacies SET name = 'Sri Venkateswara Medicals', drug_licence_no = 'TG-LIC-0012', address_line1 = 'Shop 11, Road No. 2', address_line2 = 'Banjara Hills', city = 'Hyderabad', state = 'Telangana', pin_code = '500034', phone = '+91 00000 00112', latitude = 17.412600, longitude = 78.448200, time_zone = 'Asia/Kolkata', is_24_hours = FALSE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000012';
UPDATE pharmacies SET name = 'Madhapur 24-Hour Pharmacy', drug_licence_no = 'TG-LIC-0013', address_line1 = 'Plot 41, Hitec City Main Road', address_line2 = 'Madhapur', city = 'Hyderabad', state = 'Telangana', pin_code = '500081', phone = '+91 00000 00113', latitude = 17.448600, longitude = 78.390800, time_zone = 'Asia/Kolkata', is_24_hours = TRUE WHERE pharmacy_id = '10000000-0000-4000-8000-000000000013';

-- Opening hours and stock are replaced as a whole (nothing else points at these rows).
DELETE FROM pharmacy_hours;
INSERT INTO pharmacy_hours (pharmacy_id, day_of_week, opens_at, closes_at)
VALUES
    -- 01 Sai Krupa Chemists & Druggists (hours A: Mon-Sat 09:00-22:00, Sun 10:00-20:00)
    ('10000000-0000-4000-8000-000000000001', 'MONDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000001', 'TUESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000001', 'WEDNESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000001', 'THURSDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000001', 'FRIDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000001', 'SATURDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000001', 'SUNDAY', '10:00', '20:00'),
    -- 03 Shree Ganesh Medical Hall (hours B: Mon-Sat 09:30-21:00, Sun closed)
    ('10000000-0000-4000-8000-000000000003', 'MONDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000003', 'TUESDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000003', 'WEDNESDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000003', 'THURSDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000003', 'FRIDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000003', 'SATURDAY', '09:30', '21:00'),
    -- 04 Connaught Medical Hall (hours A: Mon-Sat 09:00-22:00, Sun 10:00-20:00)
    ('10000000-0000-4000-8000-000000000004', 'MONDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000004', 'TUESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000004', 'WEDNESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000004', 'THURSDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000004', 'FRIDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000004', 'SATURDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000004', 'SUNDAY', '10:00', '20:00'),
    -- 05 Saket Wellness Chemist (hours A: Mon-Sat 09:00-22:00, Sun 10:00-20:00)
    ('10000000-0000-4000-8000-000000000005', 'MONDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000005', 'TUESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000005', 'WEDNESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000005', 'THURSDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000005', 'FRIDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000005', 'SATURDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000005', 'SUNDAY', '10:00', '20:00'),
    -- 07 Namma Medicals (hours A: Mon-Sat 09:00-22:00, Sun 10:00-20:00)
    ('10000000-0000-4000-8000-000000000007', 'MONDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000007', 'TUESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000007', 'WEDNESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000007', 'THURSDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000007', 'FRIDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000007', 'SATURDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000007', 'SUNDAY', '10:00', '20:00'),
    -- 08 Indiranagar Care Pharmacy (hours A: Mon-Sat 09:00-22:00, Sun 10:00-20:00)
    ('10000000-0000-4000-8000-000000000008', 'MONDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000008', 'TUESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000008', 'WEDNESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000008', 'THURSDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000008', 'FRIDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000008', 'SATURDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000008', 'SUNDAY', '10:00', '20:00'),
    -- 09 Jayanagar Medical Hall (hours B: Mon-Sat 09:30-21:00, Sun closed)
    ('10000000-0000-4000-8000-000000000009', 'MONDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000009', 'TUESDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000009', 'WEDNESDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000009', 'THURSDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000009', 'FRIDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000009', 'SATURDAY', '09:30', '21:00'),
    -- 10 Sri Murugan Medicals (hours A: Mon-Sat 09:00-22:00, Sun 10:00-20:00)
    ('10000000-0000-4000-8000-000000000010', 'MONDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000010', 'TUESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000010', 'WEDNESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000010', 'THURSDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000010', 'FRIDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000010', 'SATURDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000010', 'SUNDAY', '10:00', '20:00'),
    -- 11 Adyar Health Pharmacy (hours B: Mon-Sat 09:30-21:00, Sun closed)
    ('10000000-0000-4000-8000-000000000011', 'MONDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000011', 'TUESDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000011', 'WEDNESDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000011', 'THURSDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000011', 'FRIDAY', '09:30', '21:00'),
    ('10000000-0000-4000-8000-000000000011', 'SATURDAY', '09:30', '21:00'),
    -- 12 Sri Venkateswara Medicals (hours A: Mon-Sat 09:00-22:00, Sun 10:00-20:00)
    ('10000000-0000-4000-8000-000000000012', 'MONDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000012', 'TUESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000012', 'WEDNESDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000012', 'THURSDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000012', 'FRIDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000012', 'SATURDAY', '09:00', '22:00'),
    ('10000000-0000-4000-8000-000000000012', 'SUNDAY', '10:00', '20:00');

DELETE FROM pharmacy_stock;
-- Columns, in order: 1 = metformin 500 mg tablet, 2 = telmisartan 40 mg tablet, 3 = atorvastatin 10 mg tablet, 4 = levothyroxine 50 mcg tablet, 5 = salbutamol inhaler, 6 = alprazolam 0.5 mg tablet (controlled), 7 = insulin glargine pen
-- Letters: I = IN_STOCK, L = LOW, O = OUT, - = no row
INSERT INTO pharmacy_stock (pharmacy_id, drug_key, stock_status)
VALUES
    -- 01 Sai Krupa Chemists & Druggists: IIILI-I
    ('10000000-0000-4000-8000-000000000001', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000001', 'telmisartan:40mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000001', 'atorvastatin:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000001', 'levothyroxine:50mcg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000001', 'salbutamol:100mcg/dose:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000001', 'insulin-glargine:100iu/ml:pen-injector', 'IN_STOCK'),
    -- 02 Jeevan Jyoti 24x7 Pharmacy: ILIIILO
    ('10000000-0000-4000-8000-000000000002', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000002', 'telmisartan:40mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000002', 'atorvastatin:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000002', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000002', 'salbutamol:100mcg/dose:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000002', 'alprazolam:0.5mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000002', 'insulin-glargine:100iu/ml:pen-injector', 'OUT'),
    -- 03 Shree Ganesh Medical Hall: LI-IO--
    ('10000000-0000-4000-8000-000000000003', 'metformin:500mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000003', 'telmisartan:40mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000003', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000003', 'salbutamol:100mcg/dose:inhaler', 'OUT'),
    -- 04 Connaught Medical Hall: III-IIL
    ('10000000-0000-4000-8000-000000000004', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000004', 'telmisartan:40mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000004', 'atorvastatin:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000004', 'salbutamol:100mcg/dose:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000004', 'alprazolam:0.5mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000004', 'insulin-glargine:100iu/ml:pen-injector', 'LOW'),
    -- 05 Saket Wellness Chemist: OILI--I
    ('10000000-0000-4000-8000-000000000005', 'metformin:500mg:tablet', 'OUT'),
    ('10000000-0000-4000-8000-000000000005', 'telmisartan:40mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000005', 'atorvastatin:10mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000005', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000005', 'insulin-glargine:100iu/ml:pen-injector', 'IN_STOCK'),
    -- 06 Karol Bagh 24x7 Medicos: IIIILOI
    ('10000000-0000-4000-8000-000000000006', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000006', 'telmisartan:40mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000006', 'atorvastatin:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000006', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000006', 'salbutamol:100mcg/dose:inhaler', 'LOW'),
    ('10000000-0000-4000-8000-000000000006', 'alprazolam:0.5mg:tablet', 'OUT'),
    ('10000000-0000-4000-8000-000000000006', 'insulin-glargine:100iu/ml:pen-injector', 'IN_STOCK'),
    -- 07 Namma Medicals: IILIILI
    ('10000000-0000-4000-8000-000000000007', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000007', 'telmisartan:40mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000007', 'atorvastatin:10mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000007', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000007', 'salbutamol:100mcg/dose:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000007', 'alprazolam:0.5mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000007', 'insulin-glargine:100iu/ml:pen-injector', 'IN_STOCK'),
    -- 08 Indiranagar Care Pharmacy: ILI-I-O
    ('10000000-0000-4000-8000-000000000008', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000008', 'telmisartan:40mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000008', 'atorvastatin:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000008', 'salbutamol:100mcg/dose:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000008', 'insulin-glargine:100iu/ml:pen-injector', 'OUT'),
    -- 09 Jayanagar Medical Hall: LIII---
    ('10000000-0000-4000-8000-000000000009', 'metformin:500mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000009', 'telmisartan:40mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000009', 'atorvastatin:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000009', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    -- 10 Sri Murugan Medicals: II-LIII
    ('10000000-0000-4000-8000-000000000010', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000010', 'telmisartan:40mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000010', 'levothyroxine:50mcg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000010', 'salbutamol:100mcg/dose:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000010', 'alprazolam:0.5mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000010', 'insulin-glargine:100iu/ml:pen-injector', 'IN_STOCK'),
    -- 11 Adyar Health Pharmacy: IOIII-L
    ('10000000-0000-4000-8000-000000000011', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000011', 'telmisartan:40mg:tablet', 'OUT'),
    ('10000000-0000-4000-8000-000000000011', 'atorvastatin:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000011', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000011', 'salbutamol:100mcg/dose:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000011', 'insulin-glargine:100iu/ml:pen-injector', 'LOW'),
    -- 12 Sri Venkateswara Medicals: IIIIL-I
    ('10000000-0000-4000-8000-000000000012', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000012', 'telmisartan:40mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000012', 'atorvastatin:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000012', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000012', 'salbutamol:100mcg/dose:inhaler', 'LOW'),
    ('10000000-0000-4000-8000-000000000012', 'insulin-glargine:100iu/ml:pen-injector', 'IN_STOCK'),
    -- 13 Madhapur 24-Hour Pharmacy: LIIOILI
    ('10000000-0000-4000-8000-000000000013', 'metformin:500mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000013', 'telmisartan:40mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000013', 'atorvastatin:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000013', 'levothyroxine:50mcg:tablet', 'OUT'),
    ('10000000-0000-4000-8000-000000000013', 'salbutamol:100mcg/dose:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000013', 'alprazolam:0.5mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000013', 'insulin-glargine:100iu/ml:pen-injector', 'IN_STOCK');
