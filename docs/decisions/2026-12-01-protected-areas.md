# Protected areas in the report

Decided with Gál Timea, 2026-12-01.

- **Data:** Natura 2000 (end 2024) and the Nationally designated areas (NatDA, July 2026), both from the EEA
  (CC BY 4.0); outside Europe the OpenStreetMap protected areas through Overture Maps (ODbL). Not the WDPA:
  its terms forbid commercial use. Built by the "Build protected areas" workflow
  (`tool/protected_build.py`) as zoom-10 vector tiles in R2 (`protected/tiles/`); read by
  `protect/ProtectedData`. In the countries the EEA covers in full only the EEA data counts; elsewhere the
  report says the map may miss areas.
- **Which options:** small water turbine, small wind turbine, ground-source heat pump, biogas.
- **Inside a strict protected area** (Natura 2000, national parks, nature reserves; IUCN I–IV or none): the
  option is left out of the ranking and gets no page. "Protected areas and permits", after the sensitivity
  page, names the area and says why ("usually not permitted, or only with a special environmental permit"),
  and where the option would have stood. Gál Timea chose this for all four, knowing that Natura 2000 also covers
  villages.
- **Within 1 km, or inside a landscape protection (IUCN V/VI):** the option stays ranked, with a warning
  under the ranking and on that page.
- **Ground-source heat pump:** always the drilling note (water-protection zones and drilling rules have no
  map; permits from the water authority, in Romania Apele Române; ask the town hall).
- **Not checked** (data not built or unreadable): the page says so and asks the person to check with the
  environmental agency; no source line then.

## 2026-12-03: without the EEA data

The EEA's servers kept answering 504 Gateway Timeout. Gál Timea decided: the build does not wait for them.
- When the EEA files cannot be had, `tool/protected_build.py` builds with OpenStreetMap only and writes
  `"eea": false`; the workflow uploads it as `protected/tiles/areas.sources.json` (and warns in the run).
- The backend reads that file with the index. Without the EEA data (or without the file), OpenStreetMap counts in
  every country, every check is "may be incomplete", and the report names only OpenStreetMap: "This map may miss
  protected areas: the official European data could not be included this time."
- Once the EEA is back: run the workflow again, then restart the backend so it reads the new index.
- Copernicus Land Monitoring Service "N2K" was looked at: free to use, but it is land cover in selected
  grassland-rich Natura 2000 sites (2 km buffer, 2018), not all sites and no national areas; also hosted by the EEA.

## 2026-12-03: official national data outside Europe

- Inside a strict area: the option leaves the ranking; within 1 km (or in a weaker protection): a warning.
- Where the map may be incomplete (outside full official coverage), a box: "Ask the environmental authority ...
  before you plan a water turbine, a wind turbine, a borehole or a biogas plant."
- USA: PAD-US 4.1 (USGS, public domain), source 3. GAP 1-2 strict, GAP 3 (multiple-use public land, e.g. national
  forests) a warning, GAP 4 and the proclamation boundaries left out. In the USA only PAD-US counts.
- Canada: CPCAD (Open Government Licence – Canada), source 4: protected areas strict unless IUCN V/VI; OECMs
  (other effective conservation measures) a warning; delisted and marine areas left out.
- Australia: CAPAD terrestrial (CC BY 4.0, © Commonwealth of Australia), source 5: strict unless IUCN V/VI
  (many Indigenous Protected Areas are VI, so a warning).
- The build finds the newest CPCAD (open.canada.ca) and CAPAD (data.gov.au) itself. Not the WDPA.

## 2026-12-03: automatic refresh

Gál Timea: rather refresh more often than serve old data, but stay within the 2,000 free GitHub minutes (private
repository).
- Every day a short check (about a minute) asks each source for its newest version; the build runs only when one is
  newer than what the current data was built from. The script finds the newest versions itself (EEA folders,
  PAD-US on ScienceBase, CPCAD, CAPAD, Overture), and the report names them.
- A build that would be worse than the current data is not uploaded; the same versions are not tried again for 7 days.
- Each build has its own folder in R2; a pointer file switches the backend over (every 6 hours), the build before is
  kept for going back.

