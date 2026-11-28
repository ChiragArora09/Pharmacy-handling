-- Step 3B: insurance gets an Indian shape.
-- A policy is named by the insurer and a policy number. "Group number" is a US idea, so it goes.
-- The table is renamed in place, so any rows already saved keep their values.
ALTER TABLE insurance_plans RENAME COLUMN plan_name TO insurer_name;
ALTER TABLE insurance_plans RENAME COLUMN member_id TO policy_number;
ALTER TABLE insurance_plans DROP COLUMN group_number;
