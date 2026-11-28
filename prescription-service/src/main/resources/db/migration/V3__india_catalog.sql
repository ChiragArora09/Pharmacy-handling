-- prescription-service (Step 3A): an Indian catalogue and Indian doctors.
-- Synthetic data only. The medicine names are real Indian brand and generic names. The product
-- codes and registration numbers are invented.
--
-- Two US-only identifiers are replaced, because this application is for India:
--   medications.ndc_code    ->  product_code          (the catalogue code, for example IN-MED-0014)
--   prescribers.npi_number  ->  registration_number   (the state medical council number)
--   prescribers.fax is dropped (nobody uses it here).
--
-- The Step 2 rows are UPDATED IN PLACE (same ids), so anything that already points at them keeps working.

ALTER TABLE medications RENAME COLUMN ndc_code TO product_code;
ALTER TABLE medications RENAME INDEX ndc_code TO uq_medications_product_code;

ALTER TABLE prescribers RENAME COLUMN npi_number TO registration_number;
ALTER TABLE prescribers MODIFY COLUMN registration_number VARCHAR(30) NOT NULL;
ALTER TABLE prescribers RENAME INDEX npi_number TO uq_prescribers_registration_number;
ALTER TABLE prescribers DROP COLUMN fax;

-- medications: 17 rows. A drug key is built by the database from generic name, strength and form,
--   for example atorvastatin:10mg:tablet. Atorva 10 and Atorvastatin Tablets IP 10 mg share one key
--   on purpose: pharmacies stock many products of the same drug.
--   Alprax 0.5 and Clonotril 0.5 are marked controlled (Schedule H1 in India).
UPDATE medications SET product_code = 'IN-MED-0001', name = 'Glycomet 500', generic_name = 'metformin', strength = '500 mg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0001-01';
UPDATE medications SET product_code = 'IN-MED-0002', name = 'Glycomet 850', generic_name = 'metformin', strength = '850 mg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0002-01';
UPDATE medications SET product_code = 'IN-MED-0003', name = 'Telma 40', generic_name = 'telmisartan', strength = '40 mg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0003-01';
UPDATE medications SET product_code = 'IN-MED-0004', name = 'Telma 80', generic_name = 'telmisartan', strength = '80 mg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0004-01';
UPDATE medications SET product_code = 'IN-MED-0005', name = 'Atorva 10', generic_name = 'atorvastatin', strength = '10 mg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0005-01';
UPDATE medications SET product_code = 'IN-MED-0006', name = 'Atorvastatin Tablets IP 10 mg', generic_name = 'atorvastatin', strength = '10 mg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0006-01';
UPDATE medications SET product_code = 'IN-MED-0007', name = 'Rosuvas 10', generic_name = 'rosuvastatin', strength = '10 mg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0007-01';
UPDATE medications SET product_code = 'IN-MED-0008', name = 'Thyronorm 50', generic_name = 'levothyroxine', strength = '50 mcg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0008-01';
UPDATE medications SET product_code = 'IN-MED-0009', name = 'Amlong 5', generic_name = 'amlodipine', strength = '5 mg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0009-01';
UPDATE medications SET product_code = 'IN-MED-0010', name = 'Pantocid 40', generic_name = 'pantoprazole', strength = '40 mg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0010-01';
UPDATE medications SET product_code = 'IN-MED-0011', name = 'Omez 20', generic_name = 'omeprazole', strength = '20 mg', form = 'capsule', is_controlled = FALSE WHERE product_code = '99999-0011-01';
UPDATE medications SET product_code = 'IN-MED-0012', name = 'Asthalin Inhaler', generic_name = 'salbutamol', strength = '100 mcg/dose', form = 'inhaler', is_controlled = FALSE WHERE product_code = '99999-0012-01';
UPDATE medications SET product_code = 'IN-MED-0013', name = 'Basalog One', generic_name = 'insulin glargine', strength = '100 IU/mL', form = 'pen injector', is_controlled = FALSE WHERE product_code = '99999-0013-01';
UPDATE medications SET product_code = 'IN-MED-0014', name = 'Dolo 650', generic_name = 'paracetamol', strength = '650 mg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0014-01';
UPDATE medications SET product_code = 'IN-MED-0015', name = 'Azithral 500', generic_name = 'azithromycin', strength = '500 mg', form = 'tablet', is_controlled = FALSE WHERE product_code = '99999-0015-01';
UPDATE medications SET product_code = 'IN-MED-0016', name = 'Alprax 0.5', generic_name = 'alprazolam', strength = '0.5 mg', form = 'tablet', is_controlled = TRUE WHERE product_code = '99999-0016-01';
UPDATE medications SET product_code = 'IN-MED-0017', name = 'Clonotril 0.5', generic_name = 'clonazepam', strength = '0.5 mg', form = 'tablet', is_controlled = TRUE WHERE product_code = '99999-0017-01';

-- prescribers: 6 doctors. The registration numbers belong to no real person.
UPDATE prescribers SET registration_number = 'MMC/2009/10101', first_name = 'Anil', last_name = 'Deshpande', phone = '+91 00000 00201' WHERE registration_number = '1990001012';  -- Mumbai
UPDATE prescribers SET registration_number = 'DMC/2011/20202', first_name = 'Kavita', last_name = 'Malhotra', phone = '+91 00000 00202' WHERE registration_number = '1990001020';  -- New Delhi
UPDATE prescribers SET registration_number = 'KMC/2007/30303', first_name = 'Vikram', last_name = 'Rao', phone = '+91 00000 00203' WHERE registration_number = '1990001038';  -- Bengaluru
UPDATE prescribers SET registration_number = 'TNMC/2012/40404', first_name = 'Lakshmi', last_name = 'Narayanan', phone = '+91 00000 00204' WHERE registration_number = '1990001046';  -- Chennai
UPDATE prescribers SET registration_number = 'TSMC/2010/50505', first_name = 'Srinivas', last_name = 'Reddy', phone = '+91 00000 00205' WHERE registration_number = '1990001053';  -- Hyderabad
UPDATE prescribers SET registration_number = 'MMC/2015/10206', first_name = 'Farah', last_name = 'Sheikh', phone = '+91 00000 00206' WHERE registration_number = '1990001061';  -- Mumbai
