# The last pages, and the day the answers were started

Decided with Gál Timea, 2026-11-22.

## Two pages at the end (after the sensitivity page)

1. **Assumptions and sources** (as page 9 of the sample): an assumptions table (20 years; **no
   discounting**, the money after 20 years is the plain sum; energy prices +3% a year; panels −0.5% a
   year; parts bought again; electricity sent to the grid worth nothing; upkeep described, not
   counted; equipment prices from European shops; installation, grants, loans and permits not
   included; CO₂ factors) and the data and model sources with their versions.
2. **Limitations and about WeShape Energy:** limitations, the disclaimer, a short "About WeShape
   Energy" with the logo, and at the very end the **red notice "How old is this report?"**: when the
   answers were given (from–to), the day the PDF was worked out, the data used, valid until, and that
   after that date WeShape Energy takes no responsibility for decisions made on it. Only on this last
   page. The wording is to be checked by a lawyer (`docs/legal/questions-for-the-lawyer.md`, question 4).

`report/ClosingPages.java`, `ClosingPagesTest`.

## Data versions: automatic

Read from what the backend has loaded: electricity CO₂ (`Co2.electricityVersion()`), the World
Bank table (rate year, build date). Fixed in the code, to change with the data: PVGIS 5.3, Global
Wind Atlas 4.0, RiverATLAS, MapSPAM 2020 / ESA CCI, SoilTemp / IHFC 2024, ERA5, equipment prices
"November 2026" (`ClosingPages.PRICES_DATE`), expert parameters "version 2, 10 November 2026".

## The day the answers were started

- The app keeps `startedOn` with the answers, set the first time something is answered (cleared by
  "start again"), and sends it with the finished assessment (`startedOn`, the person's own day; today
  when not known).
- The backend keeps it (`assessments.started_on`, migration V4) when it is on or before the report's
  day and within a year of it; otherwise null, and the notice gives only the day the answers were sent.
