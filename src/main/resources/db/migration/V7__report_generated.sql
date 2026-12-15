-- The report's own dates (decided with Gál Timea, 2026-12-15). The answers keep made_on (and started_on);
-- the report has the day it was made (first opened, or regenerated) and is valid until the last day of the
-- month before, a year on from that day (valid_until, updated on each generation).
ALTER TABLE assessments ADD COLUMN generated_on DATE;

-- Updated report (PREMIUM2) only: the last day it may be regenerated, one year from buying it. Downloading
-- the kept report is always allowed. Null for the other types.
ALTER TABLE assessments ADD COLUMN regenerable_until DATE;
