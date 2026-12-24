-- Existing requests and alerts remain private until their owner explicitly opts in.
ALTER TABLE blood_requests ADD COLUMN contact_sharing_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE blood_donor_alerts ADD COLUMN contact_sharing_enabled BOOLEAN NOT NULL DEFAULT FALSE;
