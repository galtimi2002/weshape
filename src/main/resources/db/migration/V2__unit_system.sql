-- Units picked by hand in the app. Null: the usual units in the person's country.
ALTER TABLE users ADD COLUMN unit_system VARCHAR(8);
ALTER TABLE users ADD CONSTRAINT users_unit_system_check CHECK (unit_system IN ('METRIC', 'US'));
