-- A revision orders settings changes even when clocks have equal timestamps.
ALTER TABLE check_in_schedules ADD COLUMN revision BIGINT GENERATED ALWAYS AS IDENTITY;
