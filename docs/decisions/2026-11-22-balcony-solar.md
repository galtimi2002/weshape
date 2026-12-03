# Options, step 2: balcony (plug-in) solar

Date: 2026-11-22. With Gál Timea, question by question.

- **Size:** a small balcony or wall (1–2 m wide) takes **one panel**, a large one (3 m or more) **two**;
  a panel of today is about 430 W [Judgement], two behind an inverter of at most 800 W (the plug-in
  limit where there is one).
- **Direction: a new question in the app.** Under "Balcony or wall" the app now asks "Which way does
  it face?" (south / east–west / north), with the texts the roof already uses, so no new translations.
  Saved as `balconyFacing`; required when the balcony is offered (app and backend check). An
  assessment from before it: east–west, the middle case, and the report says the direction was not
  asked.
- **Yield:** PVGIS for a panel hanging **upright** (tilt 90°) facing that way; east–west is the mean of
  east and west. When PVGIS cannot be asked, the page says so and nothing is guessed.
- **Price:** the set is the whole price (the person plugs it in): complete sets in European shops,
  November 2026 (`docs/research/equipment-prices.md`): one panel **€175–350** (from €175 for 400 W [E5];
  the top for branded sets [Judgement]), two panels **€240–600** (€244–284 the cheapest 800 W sets [E5];
  branded up to about €600 [Judgement]); converted with the World Bank rates, for every country, with the
  note that shop prices elsewhere may differ.
- **Rules and tenants:** shown to owners and tenants alike. Where the expert found the rule (section 6):
  allowed up to 800 W in Germany, Austria, the Netherlands, France, Belgium and the UK (from 27 August
  2026); reported as not generally allowed in Hungary and Sweden; state by state in the US; Latin
  America: the distributor's approval; South Africa: registration. Elsewhere: "ask your grid
  operator". Tenants: the owner's agreement may be needed to fix it to the railing or wall.
- **Money:** used at home by the JRC measurements (such a small set makes under a third of the year's
  use: 60–90%, 75% counted); no export; the price +3% a year; the panels −0.5% a year; nothing replaced
  within 20 years (micro-inverters last 20–25 years, expert).
- **Page:** "Balcony solar", after rooftop solar, only when the balcony was offered.
