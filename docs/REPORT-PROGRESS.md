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
  rebuilt with `CountryTableBuilder` on Timi's computer) and `prices/InstalledPrice` (the expert's
  installed bands).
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

Agreed everywhere: no export (the left-over stays with the person, worth 0 in money, the report says
how much); installed prices from the expert's bands, by region or World Bank income group; every
figure's source in a "How it was worked out" block; the upkeep question is gone (Timi, 2026-11-22):
nothing is left out because of upkeep, every option's upkeep is written in the report; estimates of our own are marked as such; when data
is missing, say so and never guess.

## Next steps, in order

1. **Small wind, micro-hydro, biogas, clean cooking** (short; the resource table already decides
   where they can apply).
2. **Ranking:** the expert's 8 criteria and weights by priority (`calc/Scoring`, `calc/scoring.xlsx`);
   our maintenance and site-fit tiers per option still to set; the roof shared by panels and a solar
   water heater must not be counted twice.
3. **Page 1, the summary:** the recommended option, the ranked table, not recommended with the reason,
   key findings, what was missing.
4. **Sensitivity:** payback when the energy price changes; does the ranking hold.
5. **Last pages:** assumptions, data and model sources, limitations, "About WeShape Energy" with the logo.

## Open items

- For the expert: our judgements (30% fixed part of a small PV system, 15% inverter, hybrid +10%,
  battery and heat pump bands mapping, solar water heater cover above 60%, 1,100 kWh/kWp reference,
  log and pellet boiler installed prices, "garden or land" as the rural test).
- `countries.csv`: Zimbabwe's currency code (ZWL in Java, ZiG in the World Bank data).
- The R2 copy of `data/electricity-co2.csv` is rejected at start-up ("Unexpected header: <html>").
- Climate data: Timi still has to set up the Copernicus account and run the "Build climate data"
  workflow.
- Fonts: no Chinese, Japanese, Korean, Arabic or Hindi letters in the PDF yet.
