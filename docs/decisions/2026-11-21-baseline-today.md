# What the home uses and pays today (the baseline)

**Date:** 21 November 2026. **Agreed with:** Timi. Step 2 of building the report (page 2 of the
sample, "Energy baseline" and "Price assumptions"). Everything else (savings, payback, CO₂ saved) is
measured against this. Status: decided; the climate data is being prepared, the calculation is next.

## For each energy source

Yearly use (in its own unit and in kWh), yearly cost, price per kWh, and CO₂ a year; then a total.

## Decisions

1. **The price is the person's own**: what the bills say was paid ÷ the energy on them. The best and
   worst cases are this ±10%. Where there is no bill amount, a country price table, with its source
   (to be researched when needed).
2. **Gas between heating and hot water: 25% hot water, 75% heating** (as in the sample). When the gas
   is used only for heating, or only for hot water, all of it goes there.
3. **Gas in cubic metres** is turned into kWh with our country table (Romania 11.0 kWh/m³;
   2026-11-21-units-summary-en.md), not the sample's 10.8.
4. **From three months to a year**, by the season of those months and the climate of the place
   (where hardly any heating is needed, the months differ little):
   - **Gas:** the hot-water quarter is the same every month; the heating three quarters follow the
     place's heating need month by month.
   - **Electricity:** 80% the same every month, 10% following the heating need (more light and
     heating in winter), 10% following the cooling need (fans and air conditioning in the heat).
     The split is our own estimate [Judgement, WeShape]; to be checked by the expert.
   - **Bills from months without heating** (e.g. summer gas bills): the heating cannot be seen in
     them, so it is worked out from the building (size, age, insulation, windows, climate; the
     expert's method already in the backend, `HeatDemand`), and the report says it is an estimate.
   - A yearly total or an average month given instead of three months is used as it is.
5. **The climate of the place**: the average temperature of each calendar month, **2016-2025** (the
   last ten years: today's winters rather than a 30-year normal), from **ERA5** (Copernicus C3S,
   0.25° grid, about 25 km, CC-BY 4.0). The heating and cooling need of each month (degree days) are
   worked out from it with a standard formula. Built by `tool/climate_build.py` (workflow "Build
   climate data") and kept in R2 under `climate/`.
   - Copernicus also publishes ready-made degree days, but worldwide only one value per country,
     which does not follow the climate within large countries (USA, Russia, China, Brazil, Canada);
     so the grid was chosen.
