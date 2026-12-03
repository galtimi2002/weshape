# Equipment prices only, installation coming soon

Decided with Gál Timea, 2026-11-22.

## Decision

- Every price in the report is the **equipment only, installation not included**, as in the sample
  report. The equipment includes its mounting hardware and cables (panels with their rails, a boiler
  with the buffer tank it needs, a turbine with its tower).
- The prices are **European shop prices** (November 2026, taxes included, before grants,
  `docs/research/equipment-prices.md`), the same for every country, converted with the World Bank
  rates. Outside Europe the report says that shop prices can differ. With no rate the price is in
  US dollars, and the report says so.
- **Installation: coming soon.** Prices for the work will come from partner installer companies, once
  the app is linked with them. Until then the report shows no installation price. It says (one
  sentence, `report/Installers.java`): "Coming soon on our website: the companies we work with in
  your country, who do this work well, with their prices for your place."
- Work that is not equipment is **coming soon** too, so no payback or 20-year money is worked out for
  it: the boreholes of a ground-source heat pump and a biogas digester (the saving is still shown).
  These go to "Needs a price" in the ranking. Micro-hydro was already "depends on the site".
- **No estimate of our own for these** (Gál Timea, 2026-11-22), and the report says why: the cost of
  boreholes or a digester depends on the ground, the size, local firms, materials and wages (and for
  a digester, how much the person builds), and can differ several times over, so a guess could
  mislead the decision. The same "coming soon on our website" sentence follows.

## The prices

| Option | Equipment, from–to | Sources |
|---|---|---|
| Rooftop solar | €450–900 / kWp (30% fixed) | E1, E2 |
| Home battery | €150–500 / kWh | E4, E5 |
| Balcony solar | unchanged (sets) | E5 |
| Air-to-water heat pump, 8 kW | €3,500–12,000 | E6, E7 |
| Solar water heater, 200 L set, 4 people | €400–1,500 (half fixed) | E8 |
| Log boiler 25 kW + 1,000 L buffer | €5,900–10,200 | E12, E13 |
| Pellet boiler 15 kW | €3,500–12,000 | E9, E10 |
| Small wind 5 kW with tower | €700–2,400 / kW | E14 [Judgement] |
| Ground-source boreholes, biogas digester | coming soon | |

## Replaces

The installed bands by region and income group in `2026-11-22-rooftop-solar.md`, `-battery.md`,
`-heat-pump.md`, `-solar-water-heater.md`, `-boilers.md` and `-wind-water-biogas-cooking.md`. Those
files stay as the record of what was decided before.

## Typical prices, not guaranteed (Juliana and Gál Timea, 2026-11-22)

Prices differ between sellers, so the report cannot promise the price of one product. The price row
is called **"Typical price"** ("Typical price for this size" for rooftop solar), and every price note
says: "Prices differ between sellers: this is a typical range for the size, not a guaranteed price for
one product." For rooftop solar the note also gives the range per watt of panels (€0.45–0.90/W,
converted), multiplied by the size of the system. The solar yield itself comes from PVGIS 5.3.
