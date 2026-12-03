# The installers page

Decided with Gál Timea, 2026-11-30 and 2026-12-01.

- **Where:** a tab of its own ("Telepítő cégek", on phones "Telepítők"), never at the end of the report. The
  person's report is not sent to companies, and nothing about the person goes to them.
- **The companies:** from a file the backend loads (`installers/companies.json`, or `INSTALLERS_FILE`), filled
  in by the team; only companies that signed the listing agreement, with the day as `consent` (never sent
  to the app). A company with a mistake is left out and named in the log; `"active": false` hides one.
- **Regions:** ISO 3166-2 codes with the name beside them, `{"code": "RO-CJ", "name": "Cluj"}`; the codes are
  in `installers/region-codes.txt`. A wrong code leaves the company out; a name that does not fit the code is
  only a warning. No regions: the whole country.
- **Filters:** country (from the person's profile at first) and region, as small fields whose list opens
  under them with a search box (case and accents ignored); the 11 systems as chips (on a phone one
  "Category" field with ticks). The list is always alphabetical; the filters only narrow it.
  "Results: N" above it; different texts for "no company in this country" and "none for these filters".
- **Regions offered:** all of the country's top-level regions, from Unicode CLDR 49 (`regions/`, built by
  `tool/regions_build.py`), named in the person's language without the kind ("Kolozs", not "Kolozs megye";
  adjectives and genitives keep it). The field is named after them per country: county, state, land,
  province, region, canton, district, municipality, prefecture (other countries: region). Hungary: the 19
  counties and Budapest, not the cities with county rights.
- **The card:** logo (initials without one), regions or "whole country", the text about the company in the
  person's language, its systems, the website, and "Call", which only shows the number with a copy button.
  Thin green frame (#15A94B light, #1F9A54 dark), corners of 6 px.
- **Listing agreement:** `docs/legal/installer-listing-agreement-ro.pdf` (Romanian, two pages): what is shown,
  logo only if ticked and sent by e-mail, free until at least 1,000 users and then removed without obligation
  if they do not want to pay, changes or removal within 7 days, no data about users, GDPR, not a
  recommendation; signed by the administrator or someone authorised. To be read by the lawyer.
