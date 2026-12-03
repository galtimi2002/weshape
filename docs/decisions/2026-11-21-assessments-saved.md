# Finished assessments are sent to the backend and kept

**Date:** 21 November 2026. **Agreed with:** Gál Timea. Step 1 of building the report (the report itself
follows step by step; nothing is calculated here yet).

## When and what

- **Sent at the end, with one button** ("See the result", after "check your answers?"). A half-done
  assessment never leaves the app. The answers also stay in the app after sending.
- **Every assessment is kept**, each with its own report number; none overwrites another.
- Sent with it, and fixed from then on, so a report always comes out the same: the **language**, the
  **country** (date and number formats, currency), the **units** the assessment was answered in
  (metric or US; a later change in the profile does not change a report already made), the
  **currency** the bills were given in, and the person's **own calendar day**.

## Report number

`WSE-<year>-<month>-<number in the month>`, e.g. `WSE-2026-11-00417`: so that when someone writes
about a report, it can be found. Five digits: up to 99,999 reports a month.

## Dates

- **Made on:** the person's own calendar day as the app sends it, if within a day of today in UTC
  (time zones); otherwise today in UTC (a wrong clock).
- **Valid until:** the last day of the month before, a year on, whatever the day it was made: made on
  14 November 2026, valid until 31 October 2027.

## The check before keeping it

The same rules as the app's "Next" button (`AnswersCheck`): every page the answers lead to must be
answered; "Don't know" counts as an answer. Values must be among the known ones; numbers finite,
not negative and below a bound no home reaches (e.g. 25,000 kWh of electricity a month; 10–2,000 m²
of floor area; 1–30 people). Less than 50 kWh a month is let through and flagged (`LOW_ELECTRICITY`),
as the person was already asked to confirm it. The map's follow-up questions (animals, the stream,
wind) are not required, as only the map knows whether they were asked, but must be complete when
answered. A refusal names each fault; since the app already holds people back, it means a fault in
the app, and the app shows a general "try again" message.

## API

- `POST /api/v1/assessments`: send one; answers 201 with the report number and dates.
- `GET /api/v1/assessments`: the person's own, newest first, without the answers.
- `GET /api/v1/assessments/{reportNumber}`: one of the person's own, with the answers; someone
  else's is "not found".
