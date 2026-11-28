-- pharmacy-service starting data (Step 2). Synthetic data only: the pharmacies, streets and
-- phone numbers are invented (555-01xx numbers are reserved for fiction).
--
-- 13 pharmacies in 5 cities, so the traveler search has somewhere to look:
--   Boston x3, New York x3, Chicago x3, Denver x2, Seattle x2. Three are open 24 hours.
-- Opening hours (local time of each pharmacy):
--   A: Mon-Fri 08:00-21:00, Sat 09:00-18:00, Sun 10:00-16:00
--   B: Mon-Fri 09:00-19:00, Sat 09:00-14:00, Sun closed
-- Starting stock for 7 drugs (see the comment above each group). Statuses are IN_STOCK, LOW, OUT.
-- A drug a pharmacy never published has no row. All stock rows are stamped with the time this
-- migration runs, so a day later they show as "unconfirmed" until a pharmacy sets them again.
--
-- Demo path for Step 6: search from Chicago. Loop Pharmacy is nearest and River North Pharmacy next.
-- Log in as pharmacy.chicago@demo.test (Loop Pharmacy), mark a drug OUT, and search again.
-- The ids are fixed on purpose: patient-service seeds logins that point at pharmacy 01 and 07.

INSERT INTO pharmacies
    (pharmacy_id, name, ncpdp_id, address_line1, city, state, zip, phone, latitude, longitude, time_zone, is_24_hours)
VALUES
    ('10000000-0000-4000-8000-000000000001', 'Beacon Street Pharmacy', '9900001', '100 Beacon Street', 'Boston', 'MA', '02108', '617-555-0101', 42.356200, -71.069000, 'America/New_York', FALSE),
    ('10000000-0000-4000-8000-000000000002', 'Harbor 24-Hour Pharmacy', '9900002', '50 Atlantic Avenue', 'Boston', 'MA', '02110', '617-555-0102', 42.351900, -71.044700, 'America/New_York', TRUE),
    ('10000000-0000-4000-8000-000000000003', 'Fenway Pharmacy', '9900003', '200 Boylston Street', 'Boston', 'MA', '02116', '617-555-0103', 42.346700, -71.097200, 'America/New_York', FALSE),
    ('10000000-0000-4000-8000-000000000004', 'Midtown Corner Pharmacy', '9900004', '300 West 42nd Street', 'New York', 'NY', '10036', '212-555-0104', 40.754900, -73.984000, 'America/New_York', FALSE),
    ('10000000-0000-4000-8000-000000000005', 'Lower Manhattan Pharmacy', '9900005', '75 Water Street', 'New York', 'NY', '10005', '212-555-0105', 40.707500, -74.011300, 'America/New_York', FALSE),
    ('10000000-0000-4000-8000-000000000006', 'Brooklyn Heights 24-Hour Pharmacy', '9900006', '110 Court Street', 'Brooklyn', 'NY', '11201', '718-555-0106', 40.696200, -73.993600, 'America/New_York', TRUE),
    ('10000000-0000-4000-8000-000000000007', 'Loop Pharmacy', '9900007', '10 North State Street', 'Chicago', 'IL', '60602', '312-555-0107', 41.879500, -87.631600, 'America/Chicago', FALSE),
    ('10000000-0000-4000-8000-000000000008', 'River North Pharmacy', '9900008', '400 North Clark Street', 'Chicago', 'IL', '60654', '312-555-0108', 41.892000, -87.635000, 'America/Chicago', FALSE),
    ('10000000-0000-4000-8000-000000000009', 'Lakeview Pharmacy', '9900009', '3200 North Broadway', 'Chicago', 'IL', '60657', '773-555-0109', 41.940000, -87.654000, 'America/Chicago', FALSE),
    ('10000000-0000-4000-8000-000000000010', 'Capitol Hill Pharmacy', '9900010', '900 East Colfax Avenue', 'Denver', 'CO', '80218', '303-555-0110', 39.731100, -104.982600, 'America/Denver', FALSE),
    ('10000000-0000-4000-8000-000000000011', 'Cherry Creek Pharmacy', '9900011', '250 Fillmore Street', 'Denver', 'CO', '80206', '303-555-0111', 39.718000, -104.953000, 'America/Denver', FALSE),
    ('10000000-0000-4000-8000-000000000012', 'Pioneer Square Pharmacy', '9900012', '300 First Avenue South', 'Seattle', 'WA', '98104', '206-555-0112', 47.602000, -122.334000, 'America/Los_Angeles', FALSE),
    ('10000000-0000-4000-8000-000000000013', 'Queen Anne 24-Hour Pharmacy', '9900013', '500 Queen Anne Avenue North', 'Seattle', 'WA', '98109', '206-555-0113', 47.637000, -122.357000, 'America/Los_Angeles', TRUE);

INSERT INTO pharmacy_hours (pharmacy_id, day_of_week, opens_at, closes_at)
VALUES
    -- 01 Beacon Street Pharmacy (hours A: Mon-Fri 08:00-21:00, Sat 09:00-18:00, Sun 10:00-16:00)
    ('10000000-0000-4000-8000-000000000001', 'MONDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000001', 'TUESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000001', 'WEDNESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000001', 'THURSDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000001', 'FRIDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000001', 'SATURDAY', '09:00', '18:00'),
    ('10000000-0000-4000-8000-000000000001', 'SUNDAY', '10:00', '16:00'),
    -- 03 Fenway Pharmacy (hours B: Mon-Fri 09:00-19:00, Sat 09:00-14:00, Sun closed)
    ('10000000-0000-4000-8000-000000000003', 'MONDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000003', 'TUESDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000003', 'WEDNESDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000003', 'THURSDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000003', 'FRIDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000003', 'SATURDAY', '09:00', '14:00'),
    -- 04 Midtown Corner Pharmacy (hours A: Mon-Fri 08:00-21:00, Sat 09:00-18:00, Sun 10:00-16:00)
    ('10000000-0000-4000-8000-000000000004', 'MONDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000004', 'TUESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000004', 'WEDNESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000004', 'THURSDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000004', 'FRIDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000004', 'SATURDAY', '09:00', '18:00'),
    ('10000000-0000-4000-8000-000000000004', 'SUNDAY', '10:00', '16:00'),
    -- 05 Lower Manhattan Pharmacy (hours A: Mon-Fri 08:00-21:00, Sat 09:00-18:00, Sun 10:00-16:00)
    ('10000000-0000-4000-8000-000000000005', 'MONDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000005', 'TUESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000005', 'WEDNESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000005', 'THURSDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000005', 'FRIDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000005', 'SATURDAY', '09:00', '18:00'),
    ('10000000-0000-4000-8000-000000000005', 'SUNDAY', '10:00', '16:00'),
    -- 07 Loop Pharmacy (hours A: Mon-Fri 08:00-21:00, Sat 09:00-18:00, Sun 10:00-16:00)
    ('10000000-0000-4000-8000-000000000007', 'MONDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000007', 'TUESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000007', 'WEDNESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000007', 'THURSDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000007', 'FRIDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000007', 'SATURDAY', '09:00', '18:00'),
    ('10000000-0000-4000-8000-000000000007', 'SUNDAY', '10:00', '16:00'),
    -- 08 River North Pharmacy (hours A: Mon-Fri 08:00-21:00, Sat 09:00-18:00, Sun 10:00-16:00)
    ('10000000-0000-4000-8000-000000000008', 'MONDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000008', 'TUESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000008', 'WEDNESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000008', 'THURSDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000008', 'FRIDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000008', 'SATURDAY', '09:00', '18:00'),
    ('10000000-0000-4000-8000-000000000008', 'SUNDAY', '10:00', '16:00'),
    -- 09 Lakeview Pharmacy (hours B: Mon-Fri 09:00-19:00, Sat 09:00-14:00, Sun closed)
    ('10000000-0000-4000-8000-000000000009', 'MONDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000009', 'TUESDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000009', 'WEDNESDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000009', 'THURSDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000009', 'FRIDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000009', 'SATURDAY', '09:00', '14:00'),
    -- 10 Capitol Hill Pharmacy (hours A: Mon-Fri 08:00-21:00, Sat 09:00-18:00, Sun 10:00-16:00)
    ('10000000-0000-4000-8000-000000000010', 'MONDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000010', 'TUESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000010', 'WEDNESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000010', 'THURSDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000010', 'FRIDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000010', 'SATURDAY', '09:00', '18:00'),
    ('10000000-0000-4000-8000-000000000010', 'SUNDAY', '10:00', '16:00'),
    -- 11 Cherry Creek Pharmacy (hours B: Mon-Fri 09:00-19:00, Sat 09:00-14:00, Sun closed)
    ('10000000-0000-4000-8000-000000000011', 'MONDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000011', 'TUESDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000011', 'WEDNESDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000011', 'THURSDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000011', 'FRIDAY', '09:00', '19:00'),
    ('10000000-0000-4000-8000-000000000011', 'SATURDAY', '09:00', '14:00'),
    -- 12 Pioneer Square Pharmacy (hours A: Mon-Fri 08:00-21:00, Sat 09:00-18:00, Sun 10:00-16:00)
    ('10000000-0000-4000-8000-000000000012', 'MONDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000012', 'TUESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000012', 'WEDNESDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000012', 'THURSDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000012', 'FRIDAY', '08:00', '21:00'),
    ('10000000-0000-4000-8000-000000000012', 'SATURDAY', '09:00', '18:00'),
    ('10000000-0000-4000-8000-000000000012', 'SUNDAY', '10:00', '16:00');

-- Columns, in order: 1 = metformin 500 mg tablet, 2 = lisinopril 10 mg tablet, 3 = atorvastatin 20 mg tablet, 4 = levothyroxine 50 mcg tablet, 5 = albuterol inhaler, 6 = alprazolam 0.5 mg tablet (controlled), 7 = insulin glargine pen
-- Letters: I = IN_STOCK, L = LOW, O = OUT, - = no row
INSERT INTO pharmacy_stock (pharmacy_id, drug_key, stock_status)
VALUES
    -- 01 Beacon Street Pharmacy: IIILI-I
    ('10000000-0000-4000-8000-000000000001', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000001', 'lisinopril:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000001', 'atorvastatin:20mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000001', 'levothyroxine:50mcg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000001', 'albuterol:90mcg/actuation:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000001', 'insulin-glargine:100units/ml:pen-injector', 'IN_STOCK'),
    -- 02 Harbor 24-Hour Pharmacy: ILIIILO
    ('10000000-0000-4000-8000-000000000002', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000002', 'lisinopril:10mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000002', 'atorvastatin:20mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000002', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000002', 'albuterol:90mcg/actuation:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000002', 'alprazolam:0.5mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000002', 'insulin-glargine:100units/ml:pen-injector', 'OUT'),
    -- 03 Fenway Pharmacy: LI-IO--
    ('10000000-0000-4000-8000-000000000003', 'metformin:500mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000003', 'lisinopril:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000003', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000003', 'albuterol:90mcg/actuation:inhaler', 'OUT'),
    -- 04 Midtown Corner Pharmacy: III-IIL
    ('10000000-0000-4000-8000-000000000004', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000004', 'lisinopril:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000004', 'atorvastatin:20mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000004', 'albuterol:90mcg/actuation:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000004', 'alprazolam:0.5mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000004', 'insulin-glargine:100units/ml:pen-injector', 'LOW'),
    -- 05 Lower Manhattan Pharmacy: OILI--I
    ('10000000-0000-4000-8000-000000000005', 'metformin:500mg:tablet', 'OUT'),
    ('10000000-0000-4000-8000-000000000005', 'lisinopril:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000005', 'atorvastatin:20mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000005', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000005', 'insulin-glargine:100units/ml:pen-injector', 'IN_STOCK'),
    -- 06 Brooklyn Heights 24-Hour Pharmacy: IIIILOI
    ('10000000-0000-4000-8000-000000000006', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000006', 'lisinopril:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000006', 'atorvastatin:20mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000006', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000006', 'albuterol:90mcg/actuation:inhaler', 'LOW'),
    ('10000000-0000-4000-8000-000000000006', 'alprazolam:0.5mg:tablet', 'OUT'),
    ('10000000-0000-4000-8000-000000000006', 'insulin-glargine:100units/ml:pen-injector', 'IN_STOCK'),
    -- 07 Loop Pharmacy: IILIILI
    ('10000000-0000-4000-8000-000000000007', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000007', 'lisinopril:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000007', 'atorvastatin:20mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000007', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000007', 'albuterol:90mcg/actuation:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000007', 'alprazolam:0.5mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000007', 'insulin-glargine:100units/ml:pen-injector', 'IN_STOCK'),
    -- 08 River North Pharmacy: ILI-I-O
    ('10000000-0000-4000-8000-000000000008', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000008', 'lisinopril:10mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000008', 'atorvastatin:20mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000008', 'albuterol:90mcg/actuation:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000008', 'insulin-glargine:100units/ml:pen-injector', 'OUT'),
    -- 09 Lakeview Pharmacy: LIII---
    ('10000000-0000-4000-8000-000000000009', 'metformin:500mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000009', 'lisinopril:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000009', 'atorvastatin:20mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000009', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    -- 10 Capitol Hill Pharmacy: II-LIII
    ('10000000-0000-4000-8000-000000000010', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000010', 'lisinopril:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000010', 'levothyroxine:50mcg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000010', 'albuterol:90mcg/actuation:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000010', 'alprazolam:0.5mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000010', 'insulin-glargine:100units/ml:pen-injector', 'IN_STOCK'),
    -- 11 Cherry Creek Pharmacy: IOIII-L
    ('10000000-0000-4000-8000-000000000011', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000011', 'lisinopril:10mg:tablet', 'OUT'),
    ('10000000-0000-4000-8000-000000000011', 'atorvastatin:20mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000011', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000011', 'albuterol:90mcg/actuation:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000011', 'insulin-glargine:100units/ml:pen-injector', 'LOW'),
    -- 12 Pioneer Square Pharmacy: IIIIL-I
    ('10000000-0000-4000-8000-000000000012', 'metformin:500mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000012', 'lisinopril:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000012', 'atorvastatin:20mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000012', 'levothyroxine:50mcg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000012', 'albuterol:90mcg/actuation:inhaler', 'LOW'),
    ('10000000-0000-4000-8000-000000000012', 'insulin-glargine:100units/ml:pen-injector', 'IN_STOCK'),
    -- 13 Queen Anne 24-Hour Pharmacy: LIIOILI
    ('10000000-0000-4000-8000-000000000013', 'metformin:500mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000013', 'lisinopril:10mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000013', 'atorvastatin:20mg:tablet', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000013', 'levothyroxine:50mcg:tablet', 'OUT'),
    ('10000000-0000-4000-8000-000000000013', 'albuterol:90mcg/actuation:inhaler', 'IN_STOCK'),
    ('10000000-0000-4000-8000-000000000013', 'alprazolam:0.5mg:tablet', 'LOW'),
    ('10000000-0000-4000-8000-000000000013', 'insulin-glargine:100units/ml:pen-injector', 'IN_STOCK');
