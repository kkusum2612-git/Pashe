-- Old hashes cannot be reversed. Existing links remain valid until rotated.
ALTER TABLE health_passport_tokens ADD COLUMN encrypted_token TEXT;

-- Medical profile is the canonical blood group. The donor column remains a
-- compatibility projection for existing matching queries.
ALTER TABLE blood_donor_profiles DROP CONSTRAINT valid_blood_group;
ALTER TABLE blood_donor_profiles ALTER COLUMN blood_group TYPE VARCHAR(7);
ALTER TABLE blood_donor_profiles ADD CONSTRAINT valid_blood_group CHECK (
    blood_group IN ('A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-', 'UNKNOWN')
);

-- Existing donors who have never created a medical profile keep their group.
INSERT INTO health_passports (user_id, blood_group)
SELECT user_id, blood_group FROM blood_donor_profiles
ON CONFLICT (user_id) DO NOTHING;

-- Do not guess which of two contradictory self-reported groups is correct.
-- Require the owner to select their group again before receiving matches.
UPDATE health_passports p SET blood_group = 'UNKNOWN', updated_at = clock_timestamp()
FROM blood_donor_profiles d
WHERE p.user_id = d.user_id AND p.blood_group <> d.blood_group;

UPDATE blood_donor_profiles d
SET blood_group = p.blood_group,
    available = CASE WHEN p.blood_group = 'UNKNOWN' THEN FALSE ELSE d.available END,
    updated_at = clock_timestamp()
FROM health_passports p
WHERE p.user_id = d.user_id AND (p.blood_group <> d.blood_group OR p.blood_group = 'UNKNOWN');

ALTER TABLE blood_donor_profiles ADD CONSTRAINT unknown_donor_not_available
CHECK (blood_group <> 'UNKNOWN' OR NOT available);
