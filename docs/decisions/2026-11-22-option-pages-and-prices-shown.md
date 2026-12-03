# Option pages only for ranked options; how prices are shown

Decided with Gál Timea, 2026-11-22.

## Option pages

- Only the options in the **ranked options table** get a page (ranked and add-ons), **best first**,
  after "How the options were ranked". The title carries the number from that table:
  "2. Air-to-water heat pump", "1., 2. and 3. Rooftop solar" when one page holds several ranked
  variants; each column then starts with its number too ("2. Larger system with a battery").
- An option that does not suit the home, is not recommended, or waits for a price gets **no page**:
  it is named with the reason on page 1 ("Not recommended or does not apply") and on the ranking page.
- A small wind turbine, when ranked, gets a page of its own (the wind part of the old "Wind, water,
  biogas and cooking" page). `report/OptionPages.java`.

Order of the report: 1 summary, 2 your situation, 3 how the options were ranked, the ranked
options, sensitivity, assumptions and sources, limitations and about (red notice).

## How prices are shown (as the code stands)

| Where | What it says |
|---|---|
| Page 1, the recommended option | Rooftop solar without a battery, balcony solar, small wind: **"Total price = price per kWp × installed capacity"** (per kW for wind): the total range, under it "X–Y/kWp × 1.3 kWp (central …)", and the note "the price per kWp is the equipment price for each kilowatt-peak of panel capacity; multiplied by the installed capacity it gives the total price. Equipment only, installation not included. Prices differ between sellers…". Every other option: **"Typical price"**, the range and the central value, with the same last two sentences. |
| Page 1, ranked options table; the ranking page | "Typical price" / "Typical price, central case". |
| Rooftop solar page | "Typical price for this size": the range, then "(X–Y/kWp × 1.3 kWp)", or "(panels and battery)" with a battery. The note gives the range per kWp and per watt. |
| Heat pump, solar water heater, boilers | "Typical price". A ground-source heat pump: the machine "+ the boreholes (price coming soon)". |
| Small wind | "Typical price (our estimate)". |
| Balcony solar | "Price of the set" (complete plug-in sets). |
| Biogas, micro-hydro | No price: building work, "coming soon, from the companies on our website". |

Every price note ends with: "Prices differ between sellers: this is a typical range for the size,
not a guaranteed price for one product" and "Installation is not included. Coming soon on our
website: the companies we work with in your country…".

## The PDF's name

The report is saved as its number, **WSE-2026-11-00417.pdf**: the server's Content-Disposition and
the app's download. In the app, "Saved assessments" lists every kept assessment (number, place,
made → valid until, red when past) with a PDF button.
