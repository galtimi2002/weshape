# Options, step 1: rooftop solar; prices for every country

Date: 2026-11-22. With Gál Timea, question by question. The options are built one by one (rooftop solar,
balcony solar, battery, solar water heater, heat pumps, boilers, wind / hydro / biogas), then ranked.

## Prices, for every country

- **Installed prices** (equipment and installation, taxes included, before incentives), from the
  expert's cost bands (expert input v2, section 11). This replaces "equipment only"
  (`2026-11-14-report.md`): without installation the payback looked shorter than it is.
- **Rooftop solar, per watt, for a typical home system of about 5 kWp:** Central and Eastern Europe
  €0.80–1.20; Western Europe €1.20–1.80; Brazil R$2.6–5.0 (a 5 kWp system R$13,000–25,000); Australia
  $0.6–0.9; India ₹40–55; South Africa R17–24 (a 5 kW system R85,000–120,000); United States $2.3–3.6.
  Elsewhere the expert's global band by the World Bank income group: low and lower-middle income
  **$0.5–1.0**, every other country **$1.0–2.0** (the European examples fall there too); income group
  not known: $0.5–2.0, said in the report.
- **A smaller system** costs more per kWp: 30% of a 5 kWp system's price is fixed (inverter, call-out,
  connection, paperwork), 70% follows the size [Judgement, WeShape; for the expert to confirm].
- **Exchange rates:** World Bank, official rate, period average, the latest year
  (`calc/countries.csv`, built by `CountryTableBuilder` on Gál Timea's computer, yearly). A currency
  without a rate: the report shows US dollars and says why. Taxes and import duties are inside the
  expert's installed prices, so no separate VAT or duty table is needed.

## Rooftop solar

- **No export.** What the home does not use is left over and stays with the person (to store, or use for
  hot water or a car); in the money it counts 0. The report says how much is left over a year.
- **Two sizes:** *daytime*, making 1/3 of the year's electricity, and *yearly*, making all of it; both
  only as large as the roof allows. Shown together; the ranking decides.
- **Used at home, without a battery** (JRC, Huld, Ruf and Heilscher 2014, 144 households): a system
  making 1/3 of the year's use 60–90% (75% used), 1/2 of it 40–60%, all of it 20–40%; on a straight line
  between, not more below 1/3. Never above 95% [Judgement].
- **The roof:** the part facing the chosen way: a gable half (an east–west gable both halves), a hip
  roof a third, a flat roof the whole; of that 65–80% usable at 4.3–4.8 m² per kWp (expert). A chimney
  takes 2 m², a window its size plus 30 cm around. A part kept free for any other reason (not wanted,
  hard to reach, rules) is taken to be the sunny side; on a one-sided roof that leaves no rooftop solar.
  The report says what was taken off.
- **Yield:** PVGIS at the best tilt × the expert's orientation factor of the roof.
- **Money over 20 years:** the person's own electricity price, **+3% a year** (explained in the report);
  the panels make **0.5% less each year** (expert: 0.5–0.8%); the **inverter again in year 12** (expert:
  string inverters last 10–15 years, panels 25) at 15% of the system's price [Judgement, WeShape]; the
  report explains it and shows its price. Payback: the year the savings have paid the price; its
  range from the price and saving ranges combined statistically (`2026-11-14-payback-precision.md`).
- **Upkeep** is not counted in money; the report says what it needs (expert: 1–2 hours a year to look
  and rinse, a technician every 5 years).
- **Not shown:** tenants and shared buildings (needs the owner), no roof among the free spaces, no
  electricity to replace, no solar data, a roof part under 0.8 kWp.

## The sample house in Cluj (tests)

4,675 kWh a year at 1.35 lei/kWh, PVGIS 1,220 kWh/kWp, a south-facing medium gable roof (30 m², 28 m²
after the chimney, about 4.3 kWp):

| | Daytime | Yearly |
|---|---|---|
| Size | 1.3 kWp | 3.8 kWp |
| Made / used at home / left over (kWh a year) | 1,586 / about 1,175 / about 410 | 4,636 / about 1,406 / about 3,230 |
| Saved the first year | about 1,590 lei | about 1,900 lei |
| Installed price (Central and Eastern Europe band) | about 9,500–14,300 lei | about 16,500–24,700 lei |
| Payback | about 7 years (5–9) | about 10 years (7–16) |

## The page (2026-11-22, with Gál Timea)

One page, "Rooftop solar": the roof (what was taken off, how much fits, the yield of a kWp), then the
two sizes side by side, called **"Small system: what you use in the day"** and **"Larger system: a
year's electricity"** (the earlier "daytime / yearly" was not clear): size and panels, installed price,
made a year, used at home, left over, saved the first year, payback, money after 20 years, the new
inverter of year 12 (counted), CO₂ avoided. Then the **monthly production** (PVGIS shares of the year,
for each size; the monthly split of used and left over is not measured, so not shown), and "How it was
worked out": the price band and the exchange rate, the JRC measurements, the 3% a year as an
assumption, the lifetimes, how the payback range is made, the upkeep.
