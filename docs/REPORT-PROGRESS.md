# The report: where we are (hand-over note, 2026-11-22)

Read this first when continuing the report in a new conversation. Timi wants the report built **step by
step**: for each step, ask the decisions as short multiple-choice questions (one round, with a
recommended option), build it with tests, then Timi runs the tests (`./mvnw test` in IntelliJ; for the
app `flutter analyze` and `flutter test`), and only then commit. Nothing is pushed unless asked.

## How the pieces fit

- `assessment/`: saved assessments, report number, dates (`POST /api/v1/assessments`).
- `report/ReportService`: builds the report (`GET /api/v1/assessments/{reportNumber}/report.pdf`):
  XHTML pages → `ReportPdf` (openhtmltopdf). Frame and CSS: `ReportHtml`. Formats (numbers, dates,
  money, units by country): `ReportFormat`.
- Prices: `prices/CountryTable` (World Bank exchange rates and income groups, `calc/countries.csv`,
  rebuilt with `CountryTableBuilder` on Timi's computer) and `prices/InstalledPrice` (equipment
  prices from European shops, converted; the class keeps its old name).
- Money over the years: `calc/Payback` (+3% a year, panels −0.5% a year, replacements in a given year,
  payback ranges combined statistically).
- Tests use `SampleAnswers` (the Cluj house) and `BaselineTest.CLUJ` (monthly temperatures).

## Done (decisions in `docs/decisions/`)

| Page / part | Decision file |
|---|---|
| PDF frame; "Your situation and energy today" (answers, baseline, prices) | 2026-11-22-report-page-2.md, 2026-11-21-baseline-today.md |
| Resource data at the address (sun, wind, water, biomass, ground) | 2026-11-22-report-resources.md |
| Rooftop solar: small and larger system, prices for every country | 2026-11-22-rooftop-solar.md |
| Battery (third column on the rooftop page) | 2026-11-22-battery.md |
| Balcony solar (+ the app asks the balcony's direction) | 2026-11-22-balcony-solar.md |
| Solar water heater | 2026-11-22-solar-water-heater.md |
| Heat pumps (air; ground with a garden) | 2026-11-22-heat-pump.md |
| Log and pellet boilers | 2026-11-22-boilers.md |
| Small wind, micro-hydro, biogas, clean cooking (one page) | 2026-11-22-wind-water-biogas-cooking.md |
| Ranking (page after "Your situation") | 2026-11-22-ranking.md |
| Page 1, the summary | 2026-11-22-summary.md |
| Equipment prices only, installation "coming soon" (all options) | 2026-11-22-equipment-prices.md |
| Sensitivity: how robust are the results (after the option pages) | 2026-11-22-sensitivity.md |

Agreed everywhere: no export (the left-over stays with the person, worth 0 in money, the report says
how much); **equipment prices only, installation not included** (European shop prices, converted for every
country; installation "coming soon", from partner installers; boreholes and biogas digesters "coming
soon" too, so no payback for them yet, Timi 2026-11-22); every
figure's source in a "How it was worked out" block; the upkeep question is gone (Timi, 2026-11-22):
nothing is left out because of upkeep, every option's upkeep is written in the report as text
(what it needs), **never counted in the money**; the money counts only parts bought again (inverter, battery,
heat pump machine); estimates of our own are marked as such; when data
is missing, say so and never guess.

**The look of the report:** the sample PDF Timi was given, `docs/report-sample/WeShape_Energy_Report_Sample.pdf`,
with every change agreed since (`2026-11-14-report.md`, `2026-11-22-report-page-2.md`): logo, address and
coordinates at the top, "Made / Valid until / Page x of y" at the bottom, the light diagonal watermark under
the text; English only for now.

## Next steps, in order

1. **Last pages:** assumptions, data and model sources, limitations, "About WeShape Energy" with the logo.
   **Timi, 2026-11-22: a red notice on the last page** (against people who keep an old report or never
   update the app): when the answers were given (from–to: the app has to record the day the assessment
   was started and send it with the finished one; the backend keeps it), the day it was worked out,
   and the versions/dates of the data used (prices, CO₂, maps). If more than a year has passed (after
   "Valid until"), the prices, data and rules may have changed, the app was not updated, and WeShape
   Energy takes no responsibility for decisions made on it; make a new assessment. The wording to be
   checked by a lawyer: `docs/legal/questions-for-the-lawyer.md`. Timi: the notice goes **only on the very last page** (preview agreed: red frame "How old is this report?"); no red line on the other pages. Possibly a red banner in the app when an old report is opened.

## Open items

- For the expert: our judgements (30% fixed part of a small PV system, 15% inverter, hybrid +10%,
  battery and heat pump bands mapping, solar water heater cover above 60%, 1,100 kWh/kWp reference,
  "garden or land" as the rural test, small wind equipment €700–2,400/kW, the solar water heater's half
  fixed price, solar self-consumption shares used for wind, the ranking's maintenance,
  reliability and site-fit tiers).
- `countries.csv`: Zimbabwe's currency code (ZWL in Java, ZiG in the World Bank data).
- The R2 copy of `data/electricity-co2.csv` is rejected at start-up ("Unexpected header: <html>").
- Climate data: **done 2026-11-22** with "Build climate data (NCAR, no account)" (the Copernicus
  registration refused us): climate/t2m-monthly.bin.gz in R2, ERA5 2016-2025 from the NCAR copy on AWS.
  Check: Cluj −1.6 °C in January, 19.6 °C in July. The backend reads it within 5 minutes, no restart.
  Rerun the workflow once a year for a newer ten years.
- Fonts: no Chinese, Japanese, Korean, Arabic or Hindi letters in the PDF yet.
