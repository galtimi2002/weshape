---
title: "Units, countries and special cases"
---

# Units, countries and special cases

How WeShape Energy handles measurements and rules that differ between countries, and why.
Decisions of 21 November 2026, **updated 3 December 2026** (sections 9 and 10).

## Why this document

People in different countries read different numbers off their bills and buy fuel in different
ways: the same "cubic metre" of firewood, the same "litre" of bottled gas or the same "m³" of gas
can mean quite different amounts of energy. This document records, for every such place in the app,
what we ask, what we offer, what we assume, where the exceptions are and why we decided so. It is
meant for anyone who asks "why does the app do it this way?". It deliberately leaves out the
formulas; the code and its tests hold those.

Four principles run through everything below:

- **Metric inside, the person's units outside.** Everything is stored and calculated in metric.
  Only what a person sees and types is converted, at the edge.
- **The person's choice decides, not the country.** The country only sets a starting point and
  adds local options; anyone can pick any unit.
- **Ask rather than guess.** Where a number could mean two things, we ask (the litres of a gas
  bottle, a number like "1,200") or say plainly what we assume.
- **No silent gaps.** "Next" is only available when everything on a page is answered.

## 1. Metric or US units

| Topic | What the app does |
|---|---|
| Who starts on US units | People whose country is the US or a US territory (Puerto Rico, Guam, US Virgin Islands, American Samoa, Northern Mariana Islands, US Minor Outlying Islands), Liberia, Palau, Micronesia and the Marshall Islands. Everyone else starts on metric. The UK, Canada and Myanmar start on metric too. |
| Where it is chosen | At registration and when completing the profile after a Google sign-in ("Units" field, pre-set from the country). Later in the account window (click the initials, top right), with the full names "Metric (m, km, °C)" and "US (ft, mi, °F)". |
| Where it is saved | On the profile, so it follows the person to every device. Not chosen means "the usual units of my country". |
| Switching during an assessment | An assessment keeps the units it was started in, and the report is made in those units. Switching with an assessment under way first shows a red warning: the answers will be cleared and the assessment starts again. Only if the person accepts does it switch. Without an assessment under way it switches at once. |
| What changes on the map | Wind speed (m/s → mph), heights (m → ft), river distance and drilling depth (km → mi), temperatures (°C → °F), river flow (m³/s → ft³/s), river head (m → ft), the legends and their scales. kWh/m², W/m² and mW/m² stay as they are, as they are used that way in the US too. |
| What changes in the questions | Home area and plot sizes (m² → sq ft), tree, balcony and chimney/window sizes (m → ft), insulation thickness (cm → in), firewood (cords), pellet bags (40 lb), gas bottles (lb), fields (acres), and the gas bill starts on m³ in both (see section 4). |

## 2. Typing numbers

- **A dot and a comma are both the decimal mark, everywhere.** Whatever is typed, the field shows
  the mark of the language on screen: a comma in Hungarian, Romanian, German, French and most
  European languages, a dot in English. Whole numbers are typed without dot or comma.
- **"Did you mean 1,2?"** A number like "1.200" or "1,200" is 1.2 for the app, but may have been
  meant as 1200 (written with a thousands separator, as on many bills). Only on fields where large
  numbers are normal (monthly kWh, gas amounts, areas in m² or sq ft), a note asks: "Did you mean
  1,2? If you meant 1200, type 1200.", with a button that makes it 1200. Never on money fields,
  never on small amounts.
- **Plausibility notes** (they warn, they do not block): electricity under 50 kWh in a month ("Less
  than 50 kWh a month is very little for a home. Did you really mean 2 kWh?"; an empty or holiday
  home can use that little); over 3,000 kWh in a month; gas that looks like kWh when m³ is picked
  (over 1,200) or like m³ when kWh is picked (all under 40); gas over what a home can use (about
  120,000 kWh a month in any unit).
- **Numbers on screen** follow each language's decimal mark and thousands separator (1,276 · 1.276
  · 1 276) in all 59 languages; units are written the local way (м, км, м/с in Russian, Ukrainian,
  Belarusian; Chinese characters in Chinese; no space in Korean, "60m²"; the unit before the number
  in Swahili and Hausa, "m 5–10").

## 3. Question by question

What is asked, which units are offered, what is pre-selected and the special cases.

| Question | Units offered | Starts on | Special cases |
|---|---|---|---|
| Home area (slider) | m², or sq ft | m² / sq ft by the person's units | US: 200–4,300 sq ft in steps of 50. |
| Exact size of roof, garden, plot | m² or sq ft; garden and plot also the country's own units; plot also ha and acre | m² / sq ft | Local units: négyszögöl and kat. hold (Hungary), ar (Romania, Moldova), sotka (Russia, Ukraine, Belarus, Kazakhstan), mu (China), pyeong (Korea), tsubo (Japan). Offered only in those countries. |
| Fields of crops | ha, acre, and the country's own (kat. hold, ar, sotka, mu) | ha; acre in US units | |
| Firewood | stacked m³, loose m³, solid m³, 100 kg, tonne, cord | stacked m³; cord in US units | Each unit has its local name and a short explanation (see section 4). The price is asked per the unit picked. |
| Pellets (its own source) | bags, kg, tonne; in US units bags, kg, US ton (907 kg) | bags (15 kg; 40 lb in US units) | The weight of a bag can be changed (10, 25 kg bags exist). Asked only of those who pick "Pellets" as a source. |
| Gas bottles | L, kg, US gal, lb | kg; lb in US units | With litres the app asks: the bottle's size, or the gas put in? (see section 4). |
| Piped gas bill | m³, kWh, MJ, therm, CCF | m³ for everyone | Not a metric/US question: the person picks what the bill says. Yearly total possible (section 6). |
| District heating | amount paid; heat in kWh, MWh, GJ, Gcal | kWh | Or "Not on my bill (I pay by m² or a flat fee)". Romania bills in Gcal, Hungary in GJ. |
| Electricity and payments | kWh, the currency | 3 months | Or an average month ("I don't know the exact numbers"), or the last 12 months ("My bill is not monthly"). |
| Food waste | kg or lb a week | — | |
| Insulation, trees, balcony, kept-free parts | cm / m, or in / ft | by the person's units | Rounded as people say it: 5–10 cm = 2–4 in; 5–10 m = 16–33 ft. |

## 4. Fuels: why the units matter so much

### Firewood

The same "cubic metre" can differ by 40–50% in the amount of wood, depending on how it is measured.
The app works in stacked cubic metres and asks which way the person measures:

| The person says | Means | Counts as |
|---|---|---|
| stacked m³ · erdei m³ · metru ster · Raummeter · stère | one cubic metre of stacked split logs, gaps included | the reference |
| solid m³ · tömör m³ · Festmeter | the wood itself, without the gaps (as foresters measure) | 1.4 stacked m³ |
| loose m³ · ömlesztett m³ · Schüttraummeter | split logs tipped into a trailer, not stacked | 0.7 stacked m³ |
| cord (US) | a stack 4 × 4 × 8 ft | 3.62 stacked m³ |
| 100 kg (mázsa, quintal) · tonne | by weight | energy by weight; the water in the wood matters more than the species |

The kind of wood is asked too (hardwood, softwood, mixed, "I don't know"): per volume, beech gives
about 40% more than spruce, while dry against fresh changes only about 11%.

### Pellets

Most households buy pellets in bags, not by the tonne, so the question offers bags first. A US ton
is 2,000 lb (907 kg, fifty 40 lb bags), not 1,000 kg; it is offered only in US units, where the
tonne is not. Pellets used to be part of "firewood, pellets or charcoal"; they are now a source of
their own, so nobody has to type 0 for the fuel they do not use. Older saves with pellets typed get
the new pellets source automatically.

### Gas bottles

A bottle is never filled to the top: about 80% of it is liquid gas. A Romanian bottle labelled 26 L
holds about 21 L of liquid, about 11 kg. Where bottles are refilled at a station, people pay for the
litres of liquid put in. So with litres the app asks which of the two is meant, and explains why.
Most countries label bottles by the weight of gas (Hungary 11.5 kg, Poland 11 kg, Germany 5/11/33 kg,
UK 13 kg, Spain 12.5 kg, India 14.2 kg); the US by pounds (20 lb, about 4.7 gal).

### Piped gas

Bills count gas in m³, kWh, MJ (Hungarian bills show m³ and MJ), therm or CCF (US). For m³ the
energy in a cubic metre differs by country, by up to about 20% between countries, so the app uses
each country's typical value (section 5). The figure printed on a person's own bill is always more
exact than these averages.

## 5. Gas: energy in a cubic metre, by country

kWh per m³ as the meter reads it (the gross calorific value bills use). Low – typical – high, with
the source.

| Country | kWh/m³ | Source and notes |
|---|---|---|
| Hungary | 9.44 – 9.8 – 10.2 | MVM Next (63,645 MJ ≈ "at least 1,729 m³"); 34 MJ/m³ minimum for high-methane gas; middle as typical |
| Romania | 10.5 – 11.0 – 11.5 | Value on bills set by Transgaz, checked by ANRE (alba24.ro); middle as typical |
| Germany | 8.0 – 10.6 – 12.4 | Bundesnetzagentur: L-gas 8.4–11.2, H-gas 10–13.1 per normal m³, × 0.95 for the meter |
| Austria | 10.5 – 10.8 – 11.1 | Salzburg Netz 2024 bill: 11.30–11.52 per normal m³, × 0.95 |
| Netherlands | 9.5 – 9.75 – 10.0 | CBS: 31.65 MJ/m³ net, turned into gross |
| Belgium | 11.0 – 11.5 – 11.9 | Sibelga (Energuide): Brussels "usually around 11.5"; span estimated by us |
| France | 9.0 – 10.75 – 12.5 | Energie-Info: 9–12.5 by place and time; middle as typical |
| Italy | 10.4 – 10.7 – 11.0 | ARERA: conventional value 0.038576 GJ per standard m³ |
| Spain | 10.8 – 11.7 – 12.0 | Billing value 10.8–12.0, 11.70 usual (Selectra); Enagás publishes it per municipality |
| Poland | 9.44 – 10.97 – 11.2 | Tauron / PSG tariff: standard 39.5 MJ/m³, billing floor 38.0 |
| Czechia | 10.3 – 10.55 – 10.8 | ČEZ: 1 m³ ≈ 10.55 kWh |
| Slovakia | 10.4 – 10.55 – 10.7 | totalmoney.sk: × about 10.55 (a finance site, not an authority); span estimated |
| United Kingdom | 10.79 – 11.22 – 11.65 | GOV.UK: 38–41 MJ/m³ with the legal 1.02264 correction |
| Ireland | 10.85 – 11.15 – 11.45 | SEAI: 39.33 MJ/m³ (2025); bills show 10.85–11.44 |
| Ukraine | 10.3 – 10.45 – 10.6 | Gas companies publish 8,000–8,250 kcal/m³ net; households pay by volume |
| Serbia | 10.4 – 10.65 – 10.9 | Srbijagas: 10.97–11.49 per normal m³ on bills, × 0.95 |
| Russia | 9.8 – 10.3 – 10.6 | GOST 5542 minimum 31.8 MJ/m³ net; usual about 8,000 kcal/m³ net; households pay by volume |
| Türkiye | 10.4 – 10.64 – 10.9 | EPDK: 9,155 kcal/m³ = 10.64 kWh/m³ |
| United States | 10.6 – 10.73 – 10.9 | EIA: 1,037 Btu per cubic foot (2024) |
| all others | 10.0 – 10.6 – 11.4 | European high-methane gas; an estimate |

**How the values were worked out, and what is uncertain**

- **Normal vs. metered cubic metres.** Some sources give the energy per "normal" cubic metre (gas
  at 0 °C: Germany, Austria, Serbia). The meter measures warmer gas, so those values are lowered by
  about 5%.
- **Net vs. gross.** Bills use the gross (upper) value. Where only the net (lower) value is
  published (Netherlands, Ukraine, Russia), the gross is taken about 11% higher, the usual ratio
  for natural gas.
- **Only a range published** (Hungary, Romania, France): the middle is used as typical.
- **Belgium and Slovakia:** only one typical figure was found; the span around it is ours.
  Slovakia's comes from a finance site.
- **Ukraine and Russia:** households pay by the cubic metre and no gross value is published; ours
  is worked back from the published net values.
- **Hungary:** the upper end comes from the subsidy limit (63,645 MJ for "at least 1,729 m³"), the
  lower end from the minimum for high-methane gas.

## 6. Bills that are not monthly, advances, other calendars

| Case | Where | What the app does |
|---|---|---|
| Bills for two months or a year | Italy, Portugal, parts of the US, and anyone else | A link on the electricity and gas pages: "My bill is not monthly: I'll give the yearly total". Then the last 12 months' use and the amount paid are asked instead of three months (the payment page follows). "I have the exact numbers" goes back. |
| Advances (a fixed amount every month) | Hungarian átalány, German Abschlag, UK and others | A note under the electricity and gas questions: take the figures from the yearly settlement bill, as the monthly advance is only an estimate. No extra question. |
| Other calendars | Iran (Solar Hijri), Ethiopia (Ethiopian calendar), Nepal (Bikram Sambat) | The month pickers show the local month first, then the Gregorian month it mostly falls in, e.g. "Farvardin (April)" written in Persian. Each local month starts in the second half of a Gregorian month and is shown with the next one (Farvardin 21 Mar – 20 Apr = April; Meskerem 11 Sep – 10 Oct = September; Baisakh mid-April – mid-May = April). Ethiopia's short 13th month (5–6 days) is left out. Answers are kept as Gregorian months. |
| District heating in energy units | Romania (Gcal), Hungary (GJ), MWh or kWh elsewhere; by m² or flat fee in some buildings | Besides the amount paid, the heat on a month's bill with its unit, or "Not on my bill (I pay by m² or a flat fee)". |

## 7. How the assessment flows

- **Nothing missing.** "Next" stays off until everything on a page is answered, including the gas
  unit and each month, every firewood, pellet, bottle and district-heating question. "I don't know"
  for the kind of wood counts as an answer. (This replaces the earlier rule of letting people go on
  after a warning.)
- **Roof load.** For panels on a roof the building's age and material tell how much load the roof
  can take. So the building's type, size, age, material and renovation are asked of everyone for
  whom the roof is in play (roof picked as a free space, or "Not sure, you check it"), not only of
  those who heat; then they come after the sizes, with notes saying they are for the roof.
  Insulation and windows stay with heating.
- **Assessing another place.** "Assess this place" on the map while an assessment of another place
  is under way asks first: finish the started one (back where it stopped) or start a new one here
  (the old one is deleted and cannot be brought back). Closing the question stays on the map. It
  does not ask when nothing is started, for the same place, or when the assessment itself sent the
  person to the map to pick its place.
- **Back to the map** is on every step; the answers stay, and coming back goes on where it stopped.

## 8. Languages

The app speaks 59 languages (34 added on 21 November): all EU official languages and Ukrainian,
Serbian, Norwegian, Albanian, Macedonian, Bosnian, Catalan, Belarusian, Icelandic, Luxembourgish,
Basque, Galician, Welsh, Urdu, Swahili, Persian, Punjabi, Hausa, Filipino, Thai, Malay, Amharic,
Yoruba, Burmese and Nepali. Each keeps one form of address throughout (for example the polite "Sie"
in German, the familiar form in Hungarian), checked by automatic tests together with placeholders,
scripts and units. US unit names (ft, mi, °F, cord) are written the English way in every language.

Native speakers should still review Hausa, Yoruba, Amharic, Burmese, Nepali, Punjabi, Maltese, Irish
and Luxembourgish.

## 9. Other differences by country and place (added 3 December 2026)

| Topic | What differs | What the app does |
|---|---|---|
| Currency | Each country's own currency. Zimbabwe changed to the ZiG (ZWG) in 2024. | Prices and savings are shown in the country's currency; equipment prices are converted at the World Bank yearly average rate (2025). Zimbabwe uses ZWG. |
| Balcony solar (plug-in limit) | How much a plug-in system may feed into a socket: 600 W in Switzerland and the Netherlands, 800 W elsewhere. | The panels may be at most 10% over that limit: with 430 W panels, two at 800 W, one at 600 W. Sources: `docs/research/plug-in-limits.md`. |
| Which way is best for panels | In the southern hemisphere the sun is to the north. | North and south swap there; below 15° of latitude the way a roof or balcony faces barely matters, so every way counts the same (engineer, 3 December 2026). Flat-roof panels tilt 25° toward the equator. |
| Protected areas | Which official map exists. | Europe: Natura 2000 and nationally designated areas (EEA); USA: PAD-US; Canada: CPCAD; Australia: CAPAD; elsewhere, and where these could not be had: OpenStreetMap. A strict protected area at the home takes wind, water turbines, boreholes and biogas out of the ranking; one within 1 km gives a warning. Where our map may be incomplete (outside these sources, or without the EEA data), the report tells the person to ask the environmental authority. |
| Electricity CO₂ | How each country makes its electricity. | Each country's own factor (Ember, through owid-energy-data). |

## 10. Still open

- Native-speaker review of the languages listed in section 8.
- Report fonts for scripts the PDF font does not cover yet (Chinese, Japanese, Korean, Arabic
  script, Devanagari), together with their translations.
- Installation prices: coming from partner companies, by country; until then the report shows the
  equipment price only.
- The diffuse-light fallback for arid climates (the app does not yet tell climates apart).
