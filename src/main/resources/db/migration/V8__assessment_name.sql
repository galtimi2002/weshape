-- A name the person may give an assessment in the saved list (decided with Gál Timea, 2026-12-15): at most
-- 60 characters, only shown in the app and used as the downloaded file's name; the report number stays the
-- assessment's one identifier, and the name is not printed in the report.
ALTER TABLE assessments ADD COLUMN name VARCHAR(60);
