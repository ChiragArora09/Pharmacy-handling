-- prescription-service: plain-language medicine information and word-by-word search.
--
-- 1) Five text columns per medication: about, uses, how_to_take, side_effects, warnings.
--    A list is stored as lines (one item per line); the service turns the lines into a JSON list.
--    The text is general, public-level guidance for patients. It never replaces the doctor's or
--    the pharmacist's advice, and the screens say so.
-- 2) search_text: a column the database builds from name, generic name, strength and form, in lower case.
--    Search compares the typed words with the start of each word in this text, so "al", "alprazolam 0.5 mg"
--    and "Alprax 0.5" all find Alprax 0.5.

ALTER TABLE medications
    ADD COLUMN about        VARCHAR(500)  NULL,
    ADD COLUMN uses         VARCHAR(1500) NULL,
    ADD COLUMN how_to_take  VARCHAR(1500) NULL,
    ADD COLUMN side_effects VARCHAR(1500) NULL,
    ADD COLUMN warnings     VARCHAR(1500) NULL,
    ADD COLUMN search_text  VARCHAR(700) GENERATED ALWAYS AS (
        LOWER(CONCAT_WS(' ', name, generic_name, strength, form))
    ) STORED;

-- One UPDATE per drug (generic name), so a brand and a generic product share the same text.
-- CHAR(10) is the line break between list items.

UPDATE medications SET
    about = 'Lowers blood sugar in type 2 diabetes. One of the most commonly prescribed diabetes medicines.',
    uses = CONCAT_WS(CHAR(10), 'Type 2 diabetes', 'Keeps blood sugar in range along with food control and exercise'),
    how_to_take = CONCAT_WS(CHAR(10), 'Take with or just after a meal', 'Swallow with water, at the same time every day', 'Do not stop on your own even if the sugar report looks good'),
    side_effects = CONCAT_WS(CHAR(10), 'Nausea, loose motions or stomach upset (usually settles in a few days)', 'Metal taste in the mouth', 'Loss of appetite'),
    warnings = CONCAT_WS(CHAR(10), 'Tell the doctor if you have kidney or liver problems', 'Avoid heavy alcohol', 'Get help at once for unusual tiredness, fast breathing or severe stomach pain', 'Tell the doctor before any scan that uses contrast dye')
WHERE generic_name = 'metformin';

UPDATE medications SET
    about = 'Lowers high blood pressure and protects the heart and kidneys.',
    uses = CONCAT_WS(CHAR(10), 'High blood pressure', 'Lowers the risk of heart attack and stroke in some patients'),
    how_to_take = CONCAT_WS(CHAR(10), 'Once a day, at the same time, with or without food', 'Keep taking it even when you feel well'),
    side_effects = CONCAT_WS(CHAR(10), 'Dizziness, mostly when you stand up quickly', 'Headache or tiredness', 'Back pain or a dry cough in some people'),
    warnings = CONCAT_WS(CHAR(10), 'Not safe in pregnancy. Tell the doctor if you are pregnant or planning a baby', 'Tell the doctor if you have kidney problems or take potassium tablets', 'Swelling of the face or lips needs urgent medical help')
WHERE generic_name = 'telmisartan';

UPDATE medications SET
    about = 'A statin that lowers cholesterol and the chance of heart attack and stroke.',
    uses = CONCAT_WS(CHAR(10), 'High cholesterol', 'Lowers the risk of heart attack and stroke'),
    how_to_take = CONCAT_WS(CHAR(10), 'Once a day, at the same time, usually at night', 'With or without food'),
    side_effects = CONCAT_WS(CHAR(10), 'Muscle ache or weakness', 'Upset stomach or gas', 'Headache'),
    warnings = CONCAT_WS(CHAR(10), 'Report unexplained muscle pain or dark urine to the doctor', 'Avoid large amounts of grapefruit juice', 'Not safe in pregnancy', 'The doctor may ask for a liver test now and then')
WHERE generic_name = 'atorvastatin';

UPDATE medications SET
    about = 'A statin that lowers cholesterol and the chance of heart attack and stroke.',
    uses = CONCAT_WS(CHAR(10), 'High cholesterol', 'Lowers the risk of heart attack and stroke'),
    how_to_take = CONCAT_WS(CHAR(10), 'Once a day, at the same time, with or without food', 'Swallow the tablet whole'),
    side_effects = CONCAT_WS(CHAR(10), 'Muscle ache or weakness', 'Headache', 'Stomach pain or constipation'),
    warnings = CONCAT_WS(CHAR(10), 'Report unexplained muscle pain or dark urine to the doctor', 'Not safe in pregnancy', 'The doctor may ask for a liver test now and then')
WHERE generic_name = 'rosuvastatin';

UPDATE medications SET
    about = 'Replaces the thyroid hormone your body is not making enough of.',
    uses = CONCAT_WS(CHAR(10), 'Underactive thyroid (hypothyroidism)'),
    how_to_take = CONCAT_WS(CHAR(10), 'Take on an empty stomach in the morning, 30 to 60 minutes before breakfast', 'Swallow with water only', 'Keep a gap of about 4 hours from calcium or iron tablets', 'Take it every day, for as long as the doctor says'),
    side_effects = CONCAT_WS(CHAR(10), 'Usually none when the dose is right', 'Too much can cause fast heartbeat, shaking, sweating, poor sleep or weight loss'),
    warnings = CONCAT_WS(CHAR(10), 'Do not stop or change the dose without asking the doctor', 'Thyroid blood tests are needed from time to time', 'Tell the doctor if you have a heart problem')
WHERE generic_name = 'levothyroxine';

UPDATE medications SET
    about = 'Relaxes blood vessels to lower blood pressure and to ease chest pain (angina).',
    uses = CONCAT_WS(CHAR(10), 'High blood pressure', 'Chest pain caused by heart disease (angina)'),
    how_to_take = CONCAT_WS(CHAR(10), 'Once a day, at the same time, with or without food', 'Keep taking it even when you feel well'),
    side_effects = CONCAT_WS(CHAR(10), 'Swollen ankles or feet', 'Flushing or headache', 'Tiredness or dizziness'),
    warnings = CONCAT_WS(CHAR(10), 'Do not stop suddenly without asking the doctor', 'Chest pain that gets worse needs urgent medical help', 'Tell the doctor if you have a liver problem')
WHERE generic_name = 'amlodipine';

UPDATE medications SET
    about = 'Reduces stomach acid. Used for acidity, heartburn and stomach ulcers.',
    uses = CONCAT_WS(CHAR(10), 'Acidity and heartburn (acid reflux)', 'Stomach and food-pipe ulcers', 'Protects the stomach when you take some painkillers'),
    how_to_take = CONCAT_WS(CHAR(10), 'Take on an empty stomach, 30 to 60 minutes before breakfast', 'Swallow whole with water. Do not crush or chew', 'Use for the time the doctor has told you'),
    side_effects = CONCAT_WS(CHAR(10), 'Headache', 'Loose motions or constipation', 'Gas or stomach pain'),
    warnings = CONCAT_WS(CHAR(10), 'Long use can lower vitamin B12 and magnesium. Ask the doctor how long to continue', 'Tell the doctor about watery diarrhoea that does not stop', 'Black stools or vomiting blood need urgent medical help')
WHERE generic_name = 'pantoprazole';

UPDATE medications SET
    about = 'Reduces stomach acid. Used for acidity, heartburn and stomach ulcers.',
    uses = CONCAT_WS(CHAR(10), 'Acidity and heartburn (acid reflux)', 'Stomach and food-pipe ulcers'),
    how_to_take = CONCAT_WS(CHAR(10), 'Take before a meal, usually before breakfast', 'Swallow the capsule whole with water. Do not open or chew it', 'Use for the time the doctor has told you'),
    side_effects = CONCAT_WS(CHAR(10), 'Headache', 'Loose motions or constipation', 'Gas, nausea or stomach pain'),
    warnings = CONCAT_WS(CHAR(10), 'Long use can lower vitamin B12 and magnesium. Ask the doctor how long to continue', 'Tell the doctor about watery diarrhoea that does not stop', 'Black stools or vomiting blood need urgent medical help')
WHERE generic_name = 'omeprazole';

UPDATE medications SET
    about = 'A quick-relief inhaler. It opens the airways within minutes.',
    uses = CONCAT_WS(CHAR(10), 'Wheezing and breathlessness in asthma', 'Breathlessness in long-term lung disease (COPD)'),
    how_to_take = CONCAT_WS(CHAR(10), 'Shake the inhaler, breathe out, then press once as you breathe in slowly', 'Use the number of puffs the doctor told you, only when needed', 'Wait about a minute before a second puff', 'Use a spacer if the doctor gave you one'),
    side_effects = CONCAT_WS(CHAR(10), 'Shaky hands', 'Fast heartbeat', 'Headache or muscle cramps'),
    warnings = CONCAT_WS(CHAR(10), 'If you need it more often than usual, or it does not help, see the doctor the same day', 'Severe breathlessness is an emergency. Go to the nearest hospital', 'Keep it with you at all times')
WHERE generic_name = 'salbutamol';

UPDATE medications SET
    about = 'A long-acting insulin that keeps blood sugar steady through the day and night.',
    uses = CONCAT_WS(CHAR(10), 'Diabetes that needs insulin'),
    how_to_take = CONCAT_WS(CHAR(10), 'Inject under the skin once a day, at the same time, as the doctor or nurse taught you', 'Change the injection spot each time', 'Use a new needle every time. Never share a pen', 'Keep unopened pens in the fridge. Never freeze them'),
    side_effects = CONCAT_WS(CHAR(10), 'Low blood sugar: sweating, shaking, hunger, confusion', 'Redness or a lump where you inject', 'Weight gain'),
    warnings = CONCAT_WS(CHAR(10), 'Check your blood sugar as the doctor advised', 'If sugar is low, take sugar or glucose at once and get help if you do not feel better', 'Never change the dose on your own')
WHERE generic_name = 'insulin glargine';

UPDATE medications SET
    about = 'Brings down fever and relieves mild to moderate pain.',
    uses = CONCAT_WS(CHAR(10), 'Fever', 'Headache, body ache and toothache', 'Mild to moderate pain'),
    how_to_take = CONCAT_WS(CHAR(10), 'Swallow with water. Take after food if it upsets the stomach', 'Keep the gap between doses that the doctor or the strip says', 'Never take more than the doctor or the strip allows in one day'),
    side_effects = CONCAT_WS(CHAR(10), 'Rare at the right dose', 'Skin rash or allergy in a few people'),
    warnings = CONCAT_WS(CHAR(10), 'Too much can damage the liver', 'Many cold and flu medicines also contain paracetamol. Do not double up', 'Avoid heavy alcohol', 'See the doctor if fever lasts more than 3 days')
WHERE generic_name = 'paracetamol';

UPDATE medications SET
    about = 'An antibiotic that fights bacterial infections.',
    uses = CONCAT_WS(CHAR(10), 'Infections of the chest, throat, ear and skin caused by bacteria', 'Some infections of the gut and urinary tract'),
    how_to_take = CONCAT_WS(CHAR(10), 'Once a day, as the doctor prescribed', 'Finish the full course even if you feel better', 'Take after food if it upsets the stomach'),
    side_effects = CONCAT_WS(CHAR(10), 'Loose motions, nausea or stomach pain', 'Vomiting in some people'),
    warnings = CONCAT_WS(CHAR(10), 'Rash, swelling or trouble breathing needs urgent medical help', 'Tell the doctor about palpitations or fainting', 'Antibiotics do not work on viral cold or flu. Take them only when prescribed')
WHERE generic_name = 'azithromycin';

UPDATE medications SET
    about = 'A calming medicine for anxiety and panic. A controlled medicine: sold only on a valid prescription.',
    uses = CONCAT_WS(CHAR(10), 'Short-term relief of anxiety', 'Panic attacks'),
    how_to_take = CONCAT_WS(CHAR(10), 'Only as the doctor prescribed, at the lowest dose and for the shortest time', 'Never share it with anyone', 'Keep it safe, away from children'),
    side_effects = CONCAT_WS(CHAR(10), 'Sleepiness or feeling slow', 'Dizziness or poor balance', 'Memory problems or confusion'),
    warnings = CONCAT_WS(CHAR(10), 'Can become a habit. Do not stop suddenly. The doctor will reduce it slowly', 'Do not drink alcohol with it', 'Do not drive or use machines until you know how it affects you', 'The pharmacy may call you or the doctor before giving it')
WHERE generic_name = 'alprazolam';

UPDATE medications SET
    about = 'Used to prevent seizures and to treat panic attacks. A controlled medicine: sold only on a valid prescription.',
    uses = CONCAT_WS(CHAR(10), 'Seizures (epilepsy)', 'Panic attacks'),
    how_to_take = CONCAT_WS(CHAR(10), 'Only as the doctor prescribed', 'Take at the same time every day', 'Never share it with anyone'),
    side_effects = CONCAT_WS(CHAR(10), 'Sleepiness or tiredness', 'Dizziness or poor balance', 'Memory problems or confusion'),
    warnings = CONCAT_WS(CHAR(10), 'Can become a habit. Do not stop suddenly, as seizures can return', 'Do not drink alcohol with it', 'Do not drive or use machines until you know how it affects you', 'The pharmacy may call you or the doctor before giving it')
WHERE generic_name = 'clonazepam';
