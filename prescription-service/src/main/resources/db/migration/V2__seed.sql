-- prescription-service starting data (Step 2). Synthetic data only.
--
-- medications: 17 rows. The NDC codes are invented (labeler 99999), not real products.
--   A drug key is built by the database from generic name, strength and form,
--   for example atorvastatin:20mg:tablet. The Lipitor row and the Atorvastatin Calcium row
--   share one key on purpose: pharmacies stock many packages of the same drug.
--   alprazolam and oxycodone/acetaminophen are marked controlled.
-- prescribers: 6 rows. The NPI numbers have a valid check digit but belong to no real person.

INSERT INTO medications (ndc_code, name, generic_name, strength, form, is_controlled)
VALUES
    ('99999-0001-01', 'Metformin Hydrochloride', 'metformin', '500 mg', 'tablet', FALSE),
    ('99999-0002-01', 'Metformin Hydrochloride', 'metformin', '1000 mg', 'tablet', FALSE),
    ('99999-0003-01', 'Lisinopril', 'lisinopril', '10 mg', 'tablet', FALSE),
    ('99999-0004-01', 'Lisinopril', 'lisinopril', '20 mg', 'tablet', FALSE),
    ('99999-0005-01', 'Lipitor', 'atorvastatin', '20 mg', 'tablet', FALSE),
    ('99999-0006-01', 'Atorvastatin Calcium', 'atorvastatin', '20 mg', 'tablet', FALSE),
    ('99999-0007-01', 'Atorvastatin Calcium', 'atorvastatin', '40 mg', 'tablet', FALSE),
    ('99999-0008-01', 'Levothyroxine Sodium', 'levothyroxine', '50 mcg', 'tablet', FALSE),
    ('99999-0009-01', 'Amlodipine Besylate', 'amlodipine', '5 mg', 'tablet', FALSE),
    ('99999-0010-01', 'Sertraline Hydrochloride', 'sertraline', '50 mg', 'tablet', FALSE),
    ('99999-0011-01', 'Omeprazole', 'omeprazole', '20 mg', 'capsule', FALSE),
    ('99999-0012-01', 'Albuterol Sulfate HFA', 'albuterol', '90 mcg/actuation', 'inhaler', FALSE),
    ('99999-0013-01', 'Insulin Glargine', 'insulin glargine', '100 units/mL', 'pen injector', FALSE),
    ('99999-0014-01', 'Losartan Potassium', 'losartan', '50 mg', 'tablet', FALSE),
    ('99999-0015-01', 'Gabapentin', 'gabapentin', '300 mg', 'capsule', FALSE),
    ('99999-0016-01', 'Alprazolam', 'alprazolam', '0.5 mg', 'tablet', TRUE),
    ('99999-0017-01', 'Oxycodone and Acetaminophen', 'oxycodone/acetaminophen', '5 mg/325 mg', 'tablet', TRUE);

INSERT INTO prescribers (npi_number, first_name, last_name, phone, fax)
VALUES
    ('1990001012', 'Priya', 'Nair', '617-555-0201', '617-555-0202'),
    ('1990001020', 'Daniel', 'Okafor', '212-555-0203', '212-555-0204'),
    ('1990001038', 'Elena', 'Rossi', '312-555-0205', '312-555-0206'),
    ('1990001046', 'Marcus', 'Chen', '303-555-0207', '303-555-0208'),
    ('1990001053', 'Sofia', 'Alvarez', '206-555-0209', '206-555-0210'),
    ('1990001061', 'Thomas', 'Becker', '617-555-0211', '617-555-0212');
