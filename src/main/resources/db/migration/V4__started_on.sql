-- The day the person started the assessment, their own calendar day (decided with Gál Timea, 2026-11-22):
-- the last page of the report says when the answers were given, from–to. Null for assessments sent
-- before the app recorded it.
ALTER TABLE assessments ADD COLUMN started_on DATE;
