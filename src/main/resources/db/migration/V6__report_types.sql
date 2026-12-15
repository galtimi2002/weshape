-- Four report types instead of two (decided with Gál Timea, 2026-12-15): FREE, PREMIUM1 (full report,
-- one-time), PREMIUM2 (updated report, regenerated for a year) and PREMIUM3 (unlimited plan, not built yet).
-- The report number still ends in FREE or PREMIUM.
ALTER TABLE assessments ALTER COLUMN tier TYPE VARCHAR(16);
ALTER TABLE assessments ALTER COLUMN tier SET DEFAULT 'FREE';
UPDATE assessments SET tier = 'PREMIUM2' WHERE tier = 'PREMIUM';
