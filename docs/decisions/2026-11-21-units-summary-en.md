# WeShape Energy – units that differ by country (summary, 21 Nov 2026)

We went through every place where the app asks for a measured amount and settled how each is shown,
typed and calculated. Everything is stored and calculated in metric on the server; only what people
see and type is converted.

## Decided and built

**Metric or US units.** Chosen at registration (pre-set from the country: US units for the US and its
territories, Liberia, Palau, Micronesia, the Marshall Islands; metric elsewhere) and changeable later in
the account window. Saved on the profile.

**Local area units.** Next to m² (sq ft), each country is offered its own units: négyszögöl and
kataszteri hold (Hungary), ar (Romania, Moldova), sotka (Russia, Ukraine, Belarus, Kazakhstan),
mu (China), pyeong (Korea), tsubo (Japan); hectares and acres for land and fields.

| Unit | m² | | Unit | m² |
|---|---|---|---|---|
| négyszögöl | 3.5966 | | ar / sotka | 100 |
| kataszteri hold | 5,754.64 (1,600 négyszögöl) | | mu | 666.67 |
| pyeong / tsubo | 3.3058 | | hectare | 10,000 |
| sq ft | 0.0929 | | acre | 4,046.86 |

**Gas bottles.** kg, litres, US gallons or lb. With litres the app asks whether they are the bottle's
size or the liquid gas put in, and explains why: a bottle is filled to only about 80%, so a 26 L
bottle holds about 21 L of liquid (about 11 kg), while where bottles are refilled by the litre people
pay for the liquid put in. Liquid gas weighs 0.51–0.58 kg/L (propane to butane), 12.7–12.9 kWh/kg.

**Firewood.** People measure it in very different ways, so the unit is picked; the backend works in
stacked m³ (one cubic metre of stacked split logs: Raummeter, metru ster, erdei m³, stère).

| Unit | Stacked m³ | Note |
|---|---|---|
| stacked m³ (Raummeter, metru ster, erdei m³, stère) | 1 | the reference |
| solid m³ (Festmeter, tömör m³) | 1.4 | the wood itself, no gaps |
| loose m³ (Schüttraummeter, ömlesztett m³) | 0.7 | split logs tipped in, not stacked |
| cord (US) | 3.62 | 4 × 4 × 8 ft = 128 ft³ stacked |
| 100 kg (mázsa, quintal) / tonne | by weight | 2.3–4.2 kWh/kg, fresh to seasoned |

Energy per stacked m³ depends on the species (Bavarian State Institute of Forestry): hardwood
1,591–1,907 kWh, softwood 1,199–1,533 kWh. The price is asked per the unit picked.

**Pellets.** Bought mostly in bags, so the unit is picked: bags (15 kg in Europe, 40 lb = 18.14 kg in
the US; the bag's weight can be changed), kg, tonnes, and with US units the US ton (2,000 lb = 907 kg,
i.e. 50 bags of 40 lb). Energy about 5 kWh per kg (5,000 kWh a tonne).

**Piped gas.** The bill's unit is picked: m³, kWh, MJ (Hungarian bills), therm or CCF (US).
kWh = MJ ÷ 3.6; 1 therm = 29.3071 kWh; 1 CCF = 2.832 m³. Cubic metres are turned into kWh with the
gas's energy in each country (gross calorific value per m³ as read on the meter):

| Country | kWh/m³ (low–typical–high) | Source |
|---|---|---|
| Hungary | 9.44 – 9.8 – 10.2 | MVM Next (63,645 MJ ≈ 1,729 m³); 34 MJ/m³ EU H-gas minimum |
| Romania | 10.5 – 11.0 – 11.5 | PCS on bills, set by Transgaz (alba24.ro citing ANRE) |
| Germany | 8.0 – 10.6 – 12.4 | Bundesnetzagentur: L-gas 8.4–11.2, H-gas 10–13.1 kWh/m³ × Zustandszahl ≈ 0.95 |
| Austria | 10.5 – 10.8 – 11.1 | Salzburg Netz 2024: 11.30–11.52 kWh/Nm³ × ≈ 0.95 |
| Netherlands | 9.5 – 9.75 – 10.0 | CBS: 31.65 MJ/m³ net → ≈ 35.1 gross |
| France | 9.0 – 10.75 – 12.5 | Energie-Info: 9–12.5 kWh/m³ |
| Italy | 10.4 – 10.7 – 11.0 | ARERA: P = 0.038576 GJ/Smc |
| Poland | 9.44 – 10.97 – 11.2 | Tauron/PSG tariff: standard 39.5 MJ/m³, floor 38.0 |
| Czechia | 10.3 – 10.55 – 10.8 | ČEZ: 1 m³ ≈ 10.55 kWh |
| United Kingdom | 10.79 – 11.22 – 11.65 | GOV.UK: 38–41 MJ/m³ × 1.02264 ÷ 3.6 |
| Türkiye | 10.4 – 10.64 – 10.9 | EPDK: 9,155 kcal/m³ = 10.64 kWh/m³ |
| United States | 10.6 – 10.73 – 10.9 | EIA: 1,037 Btu/ft³ (2024) |
| Belgium | 11.0 – 11.5 – 11.9 | Energuide (Sibelga): Brussels "usually around 11.5 kWh per m³" |
| Slovakia | 10.4 – 10.55 – 10.7 | totalmoney.sk: m³ × about 10.55 (bills show the distributor's monthly mean) |
| Ireland | 10.85 – 11.15 – 11.45 | SEAI: GCV 39.33 MJ/m³ (2025); bills × 1.02264 show 10.85–11.44 |
| Spain | 10.8 – 11.7 – 12.0 | Selectra: billing PCS 10.8–12.0, 11.70 usual; Enagás per municipality |
| Ukraine | 10.3 – 10.45 – 10.6 | lb.ua: 8,000–8,250 kcal/m³ net published by gas companies (GOST 5542 min 7,600) × 1.108; billed by volume |
| Serbia | 10.4 – 10.65 – 10.9 | Srbijagas: GCV 10.97–11.49 kWh per normal m³ (0 °C) × ≈ 0.95 |
| Russia | 9.8 – 10.3 – 10.6 | GOST 5542: net ≥ 31.8 MJ/m³ (20 °C); usual about 8,000 kcal/m³ net; billed by volume |
| others | 10.0 – 10.6 – 11.4 | European H-gas, estimate |

The figure printed on a person's own bill is always more exact than these averages.

**How the values were worked out, and what is still uncertain:**

- *Normal vs. metered m³.* Where a source gives kWh per normal m³ (0 °C; Germany, Austria, Serbia), it is
  multiplied by about 0.95 to get kWh per m³ as the meter reads it (gas at about 15 °C).
- *Net vs. gross.* Bills use the gross (upper) calorific value. Where only the net (lower) value is
  published (the Netherlands, Ukraine, Russia), the gross is taken as net × 1.108, the usual ratio
  for natural gas.
- *Typical value.* Where a source gives only a range (Hungary, Romania, France), the middle is used.
- *Belgium and Slovakia:* only one typical figure was found; the span around it is our estimate.
  Slovakia's figure comes from a finance site, not an authority.
- *Ukraine and Russia:* households pay by the cubic metre, and no gross value is published; ours is
  worked back from the net values the gas companies publish (8,000–8,250 kcal/m³) and the GOST 5542
  minimum (31.8 MJ/m³ net at 20 °C).
- *Hungary:* the upper end comes from MVM's 63,645 MJ ≈ "at least 1,729 m³" (36.8 MJ/m³); the lower end
  is the 34 MJ/m³ minimum for high-methane gas.
- *Other countries* fall back to European H-gas, 10.0–10.6–11.4 kWh/m³ (an estimate).

## Agreed and built (second round)

- **Decimal mark.** A dot or comma typed is always the decimal mark; the field shows it as the
  language writes it (comma in Hungarian, Romanian, German …; dot in English). Whole numbers are typed
  without dot or comma. Only where a thousands separator was likely meant (e.g. "1,200" kWh in a
  month), a note asks: "Did you mean 1.2? If you meant 1200, type 1200."
- **Units follow the user's choice only**, not the country: whoever picks US units gets gallons and
  cords in Romania too (the country only adds its local area units as options). The gas bill unit
  starts on m³ and people switch to what their bill says (kWh, MJ, therm, CCF). The report is exported in the units it was filled in.
- **Switching units during a report**: a red warning first ("This report was started in metric units;
  switching clears your answers and starts it again"); only if accepted does it switch and restart.

- **Nothing missing**: "Next" stays off until every question on a page is answered, including the
  gas bill unit and each month, and every firewood, pellet, bottle and district-heating question
  ("I don't know" for the kind of wood counts as an answer). Pellets are a source of their own beside
  "firewood or charcoal", so nobody has to type 0 for the one they do not use.

## Assessing another place

Choosing "Assess this place" on the map while an assessment of another place is under way asks first:
finish the started one, or start a new one here (the old one is deleted and cannot be brought back).

## Roof load

The building's type, age, material and renovation are now asked of everyone who may put panels on the
roof (roof picked as a free space, or "not sure"), not only of those who heat, because the age and
material tell how much load the roof can take. Insulation and windows stay with heating.

## Bills and calendars

- **Bills that are not monthly** (two months in Italy, Portugal, parts of the US): a link "My bill is not
  monthly: I'll give the yearly total" on the electricity and gas pages; then the last 12 months' kWh
  (or gas in its unit) and the amount paid are asked instead of three months. Back with "I have the
  exact numbers".
- **Advances** (Hungarian átalány, German Abschlag): only a note under the electricity and gas
  questions: take the figures from the yearly settlement bill.
- **Other calendars**: in Iran (Solar Hijri), Ethiopia (Ethiopian) and Nepal (Bikram Sambat) the month
  pickers show the local month, then the Gregorian one it mostly falls in ("فروردین (April)"); the
  answers stay Gregorian months. Each local month starts in the second half of a Gregorian month and is
  shown with the next one (Farvardin 21 Mar – 20 Apr = April, Meskerem 11 Sep – 10 Oct = September,
  Baisakh mid-Apr – mid-May = April); Ethiopia's 13th month (Pagume, 5–6 days) is left out.
- **District heating**: besides the amount paid, the heat on a month's bill with its unit (kWh, MWh,
  GJ, Gcal), or "not on my bill (I pay by m² or a flat fee)". Backend `DistrictHeat`: 1 GJ = 277.78 kWh,
  1 Gcal = 4.1868 GJ = 1,163 kWh, 1 MWh = 1,000 kWh.

## Still to discuss (not built)

- The report and sending the answers to the backend: Gál Timea sends what the report must look like.
