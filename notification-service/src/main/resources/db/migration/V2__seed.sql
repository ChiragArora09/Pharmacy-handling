-- notification-service starting data (Step 2): the five message templates, all EMAIL for now.
--
-- Placeholders. The service replaces each {{name}} with a real value when it builds a message:
--   {{firstName}}      the patient's first name
--   {{medication}}     the medication name
--   {{dueDate}}        the refill due date
--   {{pharmacyName}}   the prescription's home pharmacy
--   {{pharmacyPhone}}  that pharmacy's phone number
--   {{reason}}         what went wrong (FILL_PROBLEM only), for example "the medication is out of stock"

INSERT INTO notification_templates (template_code, channel, subject, body_template)
VALUES
    ('REFILL_DUE', 'EMAIL', 'Time to refill {{medication}}', 'Hi {{firstName}}, your {{medication}} is due for a refill on {{dueDate}}. Open the app and tap Request refill, and {{pharmacyName}} will get it ready.'),
    ('RENEWAL_NEEDED', 'EMAIL', '{{medication}}: you need a new prescription', 'Hi {{firstName}}, your {{medication}} has no refills left and was due on {{dueDate}}. Please contact your prescriber for a new prescription.'),
    ('REFILL_OVERDUE', 'EMAIL', 'Your {{medication}} refill is overdue', 'Hi {{firstName}}, your {{medication}} refill was due on {{dueDate}} and has not been requested yet. Open the app and tap Request refill, or call {{pharmacyName}} on {{pharmacyPhone}}.'),
    ('READY_FOR_PICKUP', 'EMAIL', 'Your {{medication}} is ready for pickup', 'Hi {{firstName}}, your {{medication}} is ready for pickup at {{pharmacyName}}. Phone: {{pharmacyPhone}}.'),
    ('FILL_PROBLEM', 'EMAIL', 'There is a problem with your {{medication}} refill', 'Hi {{firstName}}, there is a problem with your {{medication}} refill at {{pharmacyName}}: {{reason}}. Please call the pharmacy on {{pharmacyPhone}} if you have questions.');
