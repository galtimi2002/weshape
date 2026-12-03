-- Finished assessments, one row each. Every one is kept, with its own report number
-- (decided with Gál Timea, 2026-11-21: sent at the end with one button; all of them kept).

CREATE TABLE assessments (
    id              UUID          PRIMARY KEY,

    -- WSE-<year>-<month>-<number in that month>, e.g. WSE-2026-11-00417. Never reused.
    report_number   VARCHAR(24)   NOT NULL UNIQUE,

    user_id         UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),

    -- The day the report was made, in the person's own calendar day, and the last day it is valid:
    -- the last day of the month before, a year on (made 14 Nov 2026: valid until 31 Oct 2027).
    made_on         DATE          NOT NULL,
    valid_until     DATE          NOT NULL,

    -- What the report is written in and with, fixed when the assessment is sent: a later change in
    -- the profile does not change a report already made.
    language        VARCHAR(8)    NOT NULL,
    country         VARCHAR(2)    NOT NULL,
    unit_system     VARCHAR(8)    NOT NULL,
    currency        VARCHAR(3)    NOT NULL,

    latitude        DOUBLE PRECISION NOT NULL,
    longitude       DOUBLE PRECISION NOT NULL,
    address         VARCHAR(400)  NOT NULL DEFAULT '',

    -- The answers exactly as the app sent them (JSON), and what the check noticed but let through
    -- (e.g. LOW_ELECTRICITY), comma separated.
    answers         TEXT          NOT NULL,
    flags           VARCHAR(400)  NOT NULL DEFAULT '',

    CONSTRAINT assessments_unit_system_check CHECK (unit_system IN ('METRIC', 'US'))
);

CREATE INDEX idx_assessments_user ON assessments (user_id, created_at DESC);
