# Units that differ by country (decided with Gál Timea, 2026-11-21)

## Decided and built

- **Metric or US units**: chosen at registration (and when completing the profile), starting on the
  country's usual ones (US and its territories, Liberia, Palau, Micronesia, the Marshall Islands: US);
  changed later in the account window. Saved on the profile (`users.unit_system`, null = follow the
  country). Everything stays metric inside the app and on the server; only what is shown and typed
  is converted.
- **Decimal mark**: a dot or a comma is a decimal mark in every language, so "1.200" is 1.2. When a
  number looks like a thousands separator was meant (1–3 digits, a dot or comma, exactly 3 digits), a
  note under the field asks: "Did you mean 1,2? If you meant 1200, type 1200.", with a button for 1200.
- **Defaults follow the person's units first, then the country; every unit can always be picked**
  (someone in Romania can enter gallons).
- **Gas bottles**: kg by default; L in Romania and Moldova (26 L bottles); lb in US units. With litres
  the app asks whether they are the bottle's size (filled to about 80%) or the liquid gas put in
  (where bottles are refilled by the litre), and says why it asks. Backend `GasBottle.Unit`:
  LITRE, LITRE_LIQUID, KG, GALLON, LB.
- **Firewood**: stacked m³ (erdei m³, metru ster, Raummeter, stère), loose m³ (Schüttraummeter),
  solid m³ (Festmeter), 100 kg (mázsa, quintal), tonnes, cords. 1 solid ≈ 1.4 stacked ≈ 2 loose; a
  cord is 128 ft³ stacked; weights at 2.3–4.2 kWh/kg (fresh to seasoned). The price is asked per
  the unit picked. Backend `Firewood.Unit`.
- **Piped gas**: m³, kWh, MJ (Hungarian bills), therm, CCF. m³ are turned into kWh with a per-country
  calorific value table (`GasBill.KWH_PER_M3`), each value with its source (the last seven looked up on 21 Nov,
  15:55; Belgium's and Slovakia's spans are estimated around a single published figure). The table, the firewood and area conversions
  are in the English summary: [2026-11-21-units-summary-en.md](2026-11-21-units-summary-en.md).
- **Local area units**, offered by country beside m² (sq ft): négyszögöl and kataszteri hold (HU),
  ar (RO, MD), сотка (RU, UA, BY, KZ), 亩 (CN), 평 (KR), 坪 (JP); hectares and acres for land and
  fields. Fields of crops start on acres in US units, 亩 in China, hectares elsewhere. Backend
  `CropResidue.AreaUnit`.

- **Pellets** (Gál Timea, 14:11): bags (15 kg; 40 lb in US units; the bag's weight can be typed), kg,
  tonnes, and in US units the US ton (907 kg). Backend `Pellets`, about 5 kWh/kg. (It was tonnes only
  before because the backend calculation used tonnes, not because people buy them that way.)

## Agreed (Gál Timea, 13:53) and built

- Dot or comma typed is the decimal mark, shown the language's way (comma in Hungarian, dot in
  English); the "did you mean 1200?" note only where a thousands separator was likely meant (amounts
  that are normally large, like kWh or m³ a month).
- Units follow only the person's choice, not the country (the Romanian litre default goes); the report
  is exported in the units it was filled in.
- The gas bill unit starts on m³ and the person switches to what their bill says (Gál Timea, 14:43); it is
  not a metric/US question, so the country and the unit system do not pick it.
- Pellets are a source of their own beside "firewood or charcoal" (Gál Timea, 14:43), so nobody types 0 for
  the one they do not use; old saves with pellets typed get the pellets source.
- "Next" stays off until everything on a page is answered (Gál Timea, 14:41), also on the gas page (the
  unit, then each month) and the fuels page (firewood, pellets, bottles, district heating). This
  replaces 2026-11-12-firewood-and-missing-data ("continue after a warning"). "I don't know" for the
  kind of wood counts as an answer.
- Switching units with a report under way: a red warning that the report must start again; only if
  accepted.

## Assessing another place (Gál Timea, 14:50)

"Assess this place" on the map with an assessment of another place under way asks first: finish the
started one (back to where it stopped; the new place is left out) or start a new one here (the old one
is deleted, it cannot be brought back). Closing the question stays on the map. It does not ask when
nothing is started yet, for the same place, or when the assessment itself sent the person to the map
to pick its place.

## Roof load (Gál Timea, 15:05)

The building's type, age, material and renovation are asked of everyone for whom the roof is in play
(roof picked as a free space, or "not sure"), not only of those who heat: after the sizes, with notes
saying they are for the roof's load. Insulation and windows stay with heating.

Electricity under 50 kWh in a month gets a note ("very little for a home, is this right?"); it does
not stop the person, as an empty or holiday home can use that little (Gál Timea, 15:13).

## Gas values: how they were worked out, what is uncertain

Normal m³ (0 °C) × about 0.95 gives the metered m³ (Germany, Austria, Serbia); a net value × 1.108 gives
the gross that bills use (Netherlands, Ukraine, Russia); where only a range was published (Hungary,
Romania, France) the middle is the typical value. Belgium and Slovakia: one published figure, the span
is ours (Slovakia's from a finance site). Ukraine and Russia: billed by volume, no gross value published;
worked back from the net 8,000–8,250 kcal/m³ and the GOST 5542 minimum. Every country's source is in the
English summary and above each row of GasBill.KWH_PER_M3.

## Bills and calendars (Gál Timea, 16:05)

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
