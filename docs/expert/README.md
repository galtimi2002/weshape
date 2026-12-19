# Expert input for the assessment calculations

What the energy expert gave us, how the app uses it, and what is still missing. The code that
uses it is in `src/main/java/com/weshape/backend/calc/`; every number there names its section and
source, and `ExpertNumbersTest` checks the code against the expert's own worked examples.

## Files

| File | What it is |
|---|---|
| `2026-11-expert-input-answers-v2.pdf` | The expert's answers to our 12 questions (November 2026), with sources S1–S37. Values are tagged [Sourced], [Derived] or [Judgement]. |
| `2026-11-reference-values-and-weights-request.docx` | Our request for the scoring numbers (reference values, weights, exclusion limits). |
| `2026-11-reference-values-and-weights-answers.docx` | The expert's answers to it (17 November 2026): five priorities, two new criteria (reliability, site fit), exclusion limits. See `docs/decisions/2026-11-17-scoring-inputs.md`. |
| `2026-12-drawing-calculations-engineer-answers.pdf` | The engineer's answers on the drawing calculations (3 December 2026): blue = fine, red = a change, page 6 = heat-loss shares by building type and year, window U-values. Recorded row by row in `docs/drawing-calculations.md`, section 5. Final, approved. |
| `2026-12-basement-attic-new-uses-engineer-answers.pdf` | The engineer's answers on the basement, the attic and the new uses (December 2026): factors on the heating demand for a basement ceiling not insulated / insulated by building age (TABULA), Fx 0.6 (EnEV 2001), heated basement and attic, electric car, cooling, pool, pumping, cooking. Used for KAN-215 (`HeatDemand.floorFactor`, `WantedHeat`). |
| `2026-12-residential-systems-short-descriptions.pdf` | The engineer's catalogue of home systems (5 December 2026), each on-grid or off-grid, with notes on when to suggest them. Written out in `residential-systems-catalogue.md`; the report's options are to follow it. |

## The expert's own remarks (sent with the answers)

1. None of this can be guaranteed for every country: much varies by area, weather and economy.
   Information on Latin America and Africa is much harder to find.
2. Question 3 (how high is too high): national averages exist, but it is not linear; households
   have very different needs. → The warning is only a "please check", never a block.
3. Question 5 (wind): "1 acre" is a common minimum, but it really depends on the turbine size,
   tower height, local rules, noise limits and the manufacturer's instructions. → The app says
   "check" rather than "not possible" when the land is close to the limit.
4. Question 10 (areas to keep free): commercial and larger buildings can fall under other
   provisions of the International Fire Code (IFC); requirements depend on roof size, building
   layout, occupancy and the code edition adopted. → Homes only; larger buildings get "confirm
   with the fire service".
5. Question 11 (costs): prices vary a lot by country; import taxes and national commercial law
   can change equipment prices a lot. → Global bands plus the user's own quote, in local currency.

## How each section is used

| Expert section | App question(s) | Used for | Code |
|---|---|---|---|
| 1a Heating by year built | Building, era, area | Heat demand (kWh/m² × area) | `HeatDemand.byEra`, `annualKwh` |
| 1b Renovation | Renovation, when | Cut of 54% / 75%, × 0.75 realism | `HeatDemand` constants, `realCut` |
| 1c Windows | Windows | Heat demand factor (single → modern double ≈ −24%) | `HeatDemand.windowsFactor` |
| Climate zones | (from the place) | Heating × zone factor; none in hot zones | `HeatDemand.zoneFactor` |
| 2 Hot water, cooking | People, uses | Demand when bills are missing | `Household` |
| 3 Bills, 3 months | Electricity, gas | "Check" / "very high" warning by country | `UsageCheck` |
| 4 Power cuts | Power cuts, how long, full independence | Stay on the grid or not; battery advice and size | `Battery.plan`, `Battery.kwh` |
| 5 Space | Spaces, sizes, roof facing | kWp on the roof, orientation, dust | `SolarPv` |
| 6 Ownership | Ownership | Tenants: only options without landlord works | `Eligibility.filter` |
| 7 Upkeep | Hands-on | Not used: the app no longer asks it (Gál Timea, 2026-11-22); upkeep is described and counted per option in the report | – |
| 8 Profile weights | Priority | Reference values, weights and exclusion limits for **five** answers ("reliable supply" is back) | `Scoring`, read from `calc/scoring.xlsx` (edit there); scoring each option to do |
| 9 River, wind, animals, biomass | Follow-ups, maps | Hydro, wind, biogas, boiler rules | `Hydro`, `Wind`, `Eligibility` |
| 10 Areas to keep free | Exclude question | Roof edge strips (0.5 m, 1 m around windows) | to do |
| 11 Costs, lifetimes | Currency, bills | Payback | to do: partner companies' prices, else a range; not researched (`docs/decisions/2026-11-12-prices-as-ranges.md`) |
| 12 Permits | (country) | "Typical requirements, confirm locally" | to do (country table) |

## Our own research (not from the expert)

What the expert input does not cover, researched by us with sources, in `docs/research/`:

| Topic | File | Code |
|---|---|---|
| Heat pump efficiency by climate zone; air conditioners and heat pump water heaters in hot zones | `docs/research/heat-pumps.md` | `HeatPump` |
| Boiler and stove efficiency (pellet, log, wood stoves, open fire, condensing gas) | `docs/research/boilers.md` | `Boiler` |
| Energy in firewood per stacked m³ by kind of wood | `docs/research/firewood.md` | `Firewood` |
| Share of solar electricity used at home, with and without a battery | `docs/research/self-consumption.md` | `SelfConsumption` |
| CO₂ per kWh: electricity in 212 countries; gas, oil, coal, wood | `docs/research/co2.md` | `Co2` |
| Equipment prices without installation (for the report) | `docs/research/equipment-prices.md` | to do |

Decisions agreed with Gál Timea are in `docs/decisions/`. Data that changes over time is refreshed from R2 without a new
release (`docs/decisions/2026-11-13-data-refresh.md`).

## Our own choices that an expert must confirm

Marked `[Judgement, WeShape]` in the code:

- **App eras onto the expert's building classes.** 1960–1989 spans "before 1977" and "1977–2002";
  1990–2009 spans "1977–2002" and "after 2002".
- **Window type in the class values.** These are taken to include older double glazing; a mix or
  "don't know" counts as older double glazing.
- **Air conditioning.** 350 kWh a month per unit for the usage warning (the expert gives 200–500).
- **Heat of hot panels.** Not counted on top of PVGIS, which already models it; only extra dust
  (2–6%) is counted in dusty places.
- **Tenants.** Kept: plug-in panels, clean cooking and a portable battery.
- **Heat pumps in cold and mild zones.** The measured German values scaled by the lab climate ratios
  (0.861, 1.248); ground-source the same in every zone. See `docs/research/heat-pumps.md`.
- **Boiler and stove ranges without a field source.** The log boiler's low end, the stoves and the
  open fire. See `docs/research/boilers.md`.
- **Solar self-consumption for other sizes.** Larger systems: share × 1 ÷ ratio; smaller: kept;
  battery gain in proportion below 0.5 kWh/kWp. See `docs/research/self-consumption.md`.
- **CO₂ supply chain outside the UK.** Half to double the UK value. See `docs/research/co2.md`.
- **Power cut answers onto the expert's battery table.** Three cells and the off-grid days. See
  `docs/decisions/2026-11-14-power-cuts-back.md`.
- **Mapping the "wind exposure" answer onto the terrain table.** To do.

## Still missing

- **From the expert:** confirmation of our maintenance and site fit tiers for each option.
- **Data:**
  - degree-days by place (climate zone; turning 3 months of bills into a year);
  - national building typologies (TABULA);
  - a country table for permits and plug-in solar;
  - old non-condensing gas boiler efficiency.
- **Not researched, by decision:** prices (partner companies' prices, else a range).
