-- Report numbers, second form (decided with Gál Timea, 2026-12-06):
-- WSE-year-month-day-hour-minute-second-NNNNN-initials-country-tier,
-- e.g. WSE-2026-12-06-13-10-45-00001-GT-RO-PREMIUM. NNNNN counts from 00001 each day.
ALTER TABLE assessments ALTER COLUMN report_number TYPE VARCHAR(64);

-- The person's own wall-clock time when the assessment was sent (no time zone: as the app shows it).
ALTER TABLE assessments ADD COLUMN made_at TIMESTAMP;

-- The NNNNN of the report number, within made_on. Null for assessments numbered the old way.
ALTER TABLE assessments ADD COLUMN day_number INTEGER;
CREATE UNIQUE INDEX ux_assessments_day_number ON assessments (made_on, day_number);

-- FREE or PREMIUM: which report was made. Every report is PREMIUM until the free one exists.
ALTER TABLE assessments ADD COLUMN tier VARCHAR(8) NOT NULL DEFAULT 'PREMIUM';
