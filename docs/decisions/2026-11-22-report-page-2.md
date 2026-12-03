# The report, step 1: the PDF and page 2 ("Your situation and energy today")

Date: 2026-11-22. With Gál Timea. The report is built step by step, page by page; this is the first step.

## The PDF

- Made in the backend with **openhtmltopdf 1.0.10** (pure Java on PDFBox 2; no browser, fits the
  512 MB server). The pages are XHTML + CSS 2.1: tables instead of flex or grid.
- **English only** for now (Gál Timea). The numbers and dates are English as written in the person's
  country where Java knows that (en-DE: 1.234,5; en-US: November 22, 2026), and international English
  otherwise (22 November 2026, 1,234.5).
- The **units** are the ones the assessment was answered in, fixed when it was sent (metric or US:
  m² / sq ft, cm / in, kg / lb of CO₂, heating degree days in °C or °F). Money is in the currency of the
  bills: a code after the number (6,313 RON), a sign as the country writes it ($6,313; 6.313 €).
- **Frame** (from the prototype, pages 9–13): the logo, "Energy report · report number", the address and
  the coordinates at the top; "Made", "Valid until" and "Page x of y" at the bottom; the WeShape Energy
  watermark across the page, very light, under the text.
- Fonts travel with the backend: Inter (OFL 1.1, converted to TrueType outlines for PDFBox) and DejaVu
  Sans Mono for the coordinates. Inter has no Chinese, Japanese, Korean, Arabic or Hindi letters: an
  address in those scripts will not print until a fallback font is added (later, with the languages).
- Download: `GET /api/v1/assessments/{reportNumber}/report.pdf`, the owner only (someone else: 404).

## Page 2

1. **Your situation**: every answer, in the app's own English words (tool/translations.py), including
   what is kept free and why (a window with its size; the parts that are not there) and how much upkeep
   the person can do. Only what was answered is shown.
2. **Energy baseline**: one row per source: the year's use in the person's own unit and in kWh, their
   price (per own unit and per kWh), the cost and the CO₂ a year; then the total. Below it, how it was
   worked out: the months of the bills, the climate (heating degree days, the zone, ERA5), the 80/10/10
   electricity split, the 25% hot water of gas, summer bills (heating from the building), district heat
   (all year or the heating season; not on the bill), the general district CO₂ figure, the generator
   not counted, and where the CO₂ factors come from. All decided on 2026-11-21
   (2026-11-21-baseline-today.md).
3. **Price assumptions**: for every source whose price per kWh is known, the person's own price in the
   middle, **10% lower and higher** for the best and worst cases [Judgement, WeShape]. Export
   compensation comes with the solar step.

The resource data at the address (the sample's table on page 2) is the next step.

## Checked

The sample house in Cluj (tests): 4,675 kWh electricity for 6,313 RON; 1,479 m³ gas ≈ 16,265 kWh for
4,959 RON; 11,272 RON a year in all; prices 1.22 / 1.35 / 1.49 RON/kWh and 0.274 / 0.305 / 0.335 RON/kWh.
The PDF test reads these back out of the PDF and leaves it at `target/report-sample.pdf`.
