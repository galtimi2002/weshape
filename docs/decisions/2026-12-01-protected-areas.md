# Protected areas in the report

Decided with Timi, 2026-12-01.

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
  and where the option would have stood. Timi chose this for all four, knowing that Natura 2000 also covers
  villages.
- **Within 1 km, or inside a landscape protection (IUCN V/VI):** the option stays ranked, with a warning
  under the ranking and on that page.
- **Ground-source heat pump:** always the drilling note (water-protection zones and drilling rules have no
  map; permits from the water authority, in Romania Apele Române; ask the town hall).
- **Not checked** (data not built or unreadable): the page says so and asks the person to check with the
  environmental agency; no source line then.
