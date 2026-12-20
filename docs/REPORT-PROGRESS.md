# WeShapeEnergy: where we are (hand-over note, updated 2026-12-07)

Read this first in a new conversation, instead of the old chats. It covers the backend (`weshape`) and the
app (`weshape-app`). The decisions behind each part are in `docs/decisions/`.

## How we work (Gál Timea)

- Answer in Hungarian; explain so Gál Timea understands without reading code.
- Each step: ask the decisions as short multiple-choice questions with a recommended option, build it with
  tests, then **Gál Timea runs the tests** (backend `./mvnw test` or `install` in IntelliJ; app `flutter analyze`,
  `flutter test`). Commit only after green tests. **Never push**: Gál Timea pushes.
- Commits as `galtimea2002 <timea.gal1@stud.ubbcluj.ro>`, with the Co-Authored-By / Claude-Session lines.
- **New files must be `git add`-ed**: a commit of tracked files only (IntelliJ, `git commit -a`) leaves them
  out and the Render build fails (2026-12-01, `beckon.dart`).
- Deleting is not allowed in the connected folders: move `.git/*.lock` files aside, never `git stash`.
- **Never edit an applied Flyway migration** (`src/main/resources/db/migration/V*.sql`), not even a comment:
  its checksum changes and the backend no longer starts (2026-12-03, V3/V4). A change is a new `V<n>__…sql`.
- Secrets only in the gitignored `src/main/resources/application-local.yml` and on Render.
- Data sources only when their terms allow the app's (commercial) use. Not WDPA, for example.
- The app speaks informally (tu, du, ты…) where that is the friendly tone; polite in tr, id, ms.
- The report stays English until the English one is tested through; then it is translated.

## How the pieces fit

- `assessment/`: saved assessments, report number, dates (`POST /api/v1/assessments`).
- `report/ReportService`: builds the report (`GET /api/v1/assessments/{reportNumber}/report.pdf`): XHTML
  pages → `ReportPdf` (openhtmltopdf). Frame and CSS: `ReportHtml`. Formats: `ReportFormat`.
- Map data in R2, built by GitHub workflows (`.github/workflows/`): wind, hydro, biomass, geothermal,
  climate, buildings index, and now protected areas. Each is read by a `…Data` class with a tile index.
- Prices: `prices/CountryTable`, `prices/InstalledPrice`; money over the years: `calc/Payback`.
- App texts: `tool/translations.py` → `python3 tool/gen_strings.py` (59 languages) →
  `python3 tool/check_translations.py` must say 0 findings.
- Tests use `SampleAnswers` (the Cluj house) and `BaselineTest.CLUJ`.

## Done

The report (2026-11-22; decision files `2026-11-22-*.md`): summary, "Your situation", resources at the
address, ranking, a page per ranked option (rooftop solar, battery, balcony solar, solar water heater, heat
pumps, boilers, wind / water / biogas / cooking), sensitivity, assumptions and sources, limitations and the
red notice. Equipment prices only; installation "coming soon".

Report numbers, second form (2026-12-06, migration V5): `WSE-year-month-day-hour-minute-second-NNNNN-initials-country-tier`,
e.g. `WSE-2026-12-06-13-10-45-00001-GT-RO-PREMIUM`. The time is the person's own wall-clock time (the app
sends `madeAt`); NNNNN counts from 00001 each day (`day_number`); initials are last name then first name,
without accents (X when missing or non-Latin); the country is the ISO code of the place assessed (the
report's country when the place has none); the tier is FREE or PREMIUM (every report is PREMIUM for now).
All saved assessments were deleted on 2026-12-06 (test data), so numbers of the day may repeat earlier ones.

Since then:

| Part | Where |
|---|---|
| Things the map does not show (several, each checked), heights of the buildings around | `2026-11-29-things-on-the-map.md`, `2026-11-29-building-heights-around.md` |
| Trees from the canopy height map; address search through the backend (Geoapify); incident e-mails | commits of 2026-11-29 |
| The drawing: plot, the home in 3D, a flat in a block (windows, balconies, corners), trees in 3D | app commits 2026-11-29/30 |
| From the drawing into the report: rooftop solar from the drawn roof, balcony solar from the drawn balcony, a flat's heating by its place in the block, shade from buildings and trees hour by hour over a year | `docs/drawing-calculations.md` (draft) |
| Informal address in every language where it fits, with tests | app `ae00663` |
| Installers page (separate tab): companies file, filters by country, region and system, alphabetical, Call shows the number to copy | `2026-11-30-installers-page.md` |
| Every region of every country (Unicode CLDR 49, ISO 3166-2 codes), field named per country (county, state…), names without the kind, searchable lists that open under the field | same file |
| Protected areas: inside one, water/wind/ground heat pump/biogas leave the ranking (named on a page near the end); within 1 km a warning; drilling note | `2026-12-01-protected-areas.md` |
| The engineer's approved values (3 m levels, roof clearances, flat roof 25°, plug-in limit, tree crowns and 85% shade, shade warning); the approved document in English, and HU/EN PDFs | `docs/drawing-calculations.md`, `docs/expert/` |
| Units and countries updated (currency, plug-in limit, southern hemisphere, protected areas by country) | `docs/units-and-countries.md` |
| With a drawn roof the sizes step shows it ("From your drawing": shape, ridge, the side for the panels, the room) instead of asking its size and facing; "Not right? Fix it on the drawing" goes back to the 3D step. The backend no longer requires them then, and "Your situation" says "Roof as drawn" | app `roof_summary.dart`, `roof_card.dart`; backend `report/DrawnRoof.java` |
| Two more roof shapes, from Gál Timea's picture: gambrel (barn) and Dutch gable, in the 3D step, the roof card and the backend planes; the map's `gambrel` is now drawn as one. Their slopes were approved by the engineer on 3 December 2026 (gambrel 60° / 30°, the break at 40% of the half-width; a Dutch gable's hipped ends over half of it) | app `home_3d.dart`, `roof_summary.dart`; backend `calc/RoofPlanes.java` |
| The report always says why there is no turbine on the roof (UK field trial, 2008–09) | `OtherOptionsPage`, `SummaryPage` |
| "Assess this place" on the map card: three rings growing out of it (dark blue → light blue → grey), only once the card's data has loaded | app `e1acfa1`, `1c3e4f5` |

## Next steps, in order

1. **Protected areas data:** the EEA's systems were down from 2026-12-01 (still 504 on 2026-12-03). Since
   2026-12-03 the **"Build protected areas"** workflow runs without them: push, run it now, and it builds with
   OpenStreetMap only (a warning in the run; `areas.sources.json` says `"eea": false`). Reports then check
   against OpenStreetMap everywhere and say it may miss areas. **When the EEA is back:** run the workflow again,
   check the EEA field names and counts in its log, then **restart the backend on Render** (it reads the tile
   index once; the first build is picked up by itself within 5 minutes, a rebuild is not). Copernicus "N2K" is
   no substitute: only selected grassland sites, land cover, 2018, and on the EEA's servers too.
   **State on 2026-12-03 evening:** the first build with a pointer is up (`protected/builds/…`): OpenStreetMap,
   Canada (CPCAD, 21,381 areas) and Australia (CAPAD 2024, 14,492). Missing: the EEA (still 504) and PAD-US
   (ScienceBase's new "manager" links give a JavaScript page; commit 82f2cdb tries the classic
   `catalog/file/get` link). **First thing next day: look at the night's automatic run** (Gál Timea asked to be
   reminded); if PAD-US still fails, read it from the USGS PAD-US map service, as CPCAD is read.
   **Official national data outside Europe** (2026-12-03): USA PAD-US 4.1 is in the build (GAP 1-2 strict, GAP 3
   warning, GAP 4 and proclamation boundaries out); where the map may be incomplete the report shows an
   "Ask the environmental authority" box. Canada (CPCAD, src 4) and Australia (CAPAD terrestrial, src 5) too:
   strict unless IUCN V/VI, Canada's OECMs only warn. The build takes the newest CPCAD and CAPAD by itself.
   **Automatic since 2026-12-03:** the workflow looks every day for newer versions of every source and builds only
   when there is one (about monthly, Overture), into `protected/builds/<time>/`; `protected/current.json` points the
   backend at it (it looks every 6 hours: no restart). A worse build (a source missing, a count down by over a
   quarter) is not uploaded; the run turns red and GitHub e-mails. The old `protected/tiles/` folder can be deleted
   from R2 once the first build with a pointer is up.
   **The other data (agreed 2026-12-03):** the climate table moves its 10 years on by itself (checked on the 10th
   of every month, last year taken from April on, when ERA5's final data is out; each year's means kept in `climate/years/`, so only the new year is computed; the backend
   rereads it within 6 hours). "Watch map data sources" also watches the Global Wind Atlas (monthly e-mail; wind,
   rivers, geothermal and biomass are still built by hand, then the backend is restarted). Buildings index weekly,
   PVGIS monthly and the CO2 table yearly were already automatic. The repository is private: 2,000 free minutes a
   month; CI on every push is probably the biggest user.
   Idea (Gál Timea): show the protected areas on the app's map where the data is official; needs tiles at more zoom
   levels (more R2 space). Not decided.
2. **Real installer companies:** Gál Timea calls Romanian installers (Zoom pitch, 2026-12-01). Those who sign the
   listing agreement (`docs/legal/installer-listing-agreement-ro.pdf`, signed by the administrator) go into
   the companies file, with the day they signed as `consent`, logos in `logos/`. On Render: `INSTALLERS_FILE`
   pointing at the file (it is re-read when it changes). Locally `application-local.yml` points at
   `installers/companies.example.json` (two made-up companies).
3. **Drawing calculations PDF** (HU + EN, made in the 2026-11-30 chat from `docs/drawing-calculations.md`):
   goes into `docs/` only after the engineer approves the calculations (19 rows to check, including the
   4 m floor height).
4. **The lawyer:** the red notice and the disclaimer (`docs/legal/questions-for-the-lawyer.md`); also the
   listing agreement before it is sent out.
5. Later, with the paid listing (over 1,000 users; about 300–500 lei a month was mentioned to companies,
   not decided): the 3 nearest, best-suited companies in each report. Then the report's "the listing is not a
   recommendation, alphabetical" wording must change.
6. Possibly a red banner in the app when an old report is opened.

7. **Free room on the ground, from the drawing (decided with Gál Timea, 2026-12-03):**
   - *Garden or yard* — **done 2026-12-03** (app `free_area.dart`, `_GardenFree`, `_GardenDrawStep`): a house
     with a plot gets its garden as the plot less the house, and "All of it" / "Only part of it: I'll draw it"
     (rectangles dragged on the plot, several possible, counted only on the plot and off the house) / "None".
     The free m² goes into `sizes.garden`, so the report works as before; `gardenFree` and `gardenParts` are
     sent too. The garden's "keep free" parts are no longer asked then; the roof's are.
   - *Land of their own elsewhere* — **postponed (Gál Timea, 2026-12-03):** for now the places question shows
     "Land of your own elsewhere: mark it on the map" as *coming soon*, and "On open land" is no longer offered
     (still shown for older answers that had it). A free garden of 4,000 m² or more counts as land for a turbine
     (`OtherOptions.enoughLand`). Remote land and the grid: a far plot needs its own connection; whether its
     production counts for the home depends on the country (Romania: the surplus's value may pay the bills of
     the prosumer's other places with the same supplier and distributor, ANRE, Nov 2026; France: collective
     self-consumption within 2 km, 10/20 km by derogation; Spain: up to 5 km since RDL 7/2026). When built:
     (a field, say): "Do you have land of your own elsewhere?" → drawn on the map,
     its area worked out by the app. It must be empty: buildings and trees the map shows on it are named one by
     one with "Already gone (pulled down / cut)", "It's there, the rest is free" (its area taken off) and
     "I drew it wrong, I'll draw it again" (back to the drawing step, the map where it was, the outline gone,
     the answers about what was on it cleared). The wind, the sun and protected areas are then looked up at
     that land, not at the home. Still to ask the engineer: up to how far from the home the land counts as the
     home's (beyond that it needs its own grid connection, and the saving is not worked out).
     In the report it is its own line, never the garden (the garden is only the plot round the home), with
     how far it is: "Land elsewhere: about 4,200 m², 3.2 km from the home, drawn on the map"; one line each
     when there are several (Gál Timea, 2026-12-03).
   - Small wind without a drawn plot stays at `Wind.MIN_LAND_M2`, 4,000 m² (an acre: US DOE Small Wind
     Guidebook). A turbine on the roof is never offered; the report says why.
   - Small wind on a drawn plot (Gál Timea, 2026-12-03, built): the 5 kW turbine on its 20 m tower needs a
     free spot 1.5 × the tower, 30 m, from every side of the plot (the expert's rule [S17], 2026-12-04);
     the plot's shape is looked at, not its m² (`calc/TurbineSpot.java`, docs/drawing-calculations.md §7).
     Without a drawn plot, 4,000 m² as before. The wind limits stay the expert's (4.5 / 5.5 m/s at the hub,
     after the surroundings' factor), which already cover trees and buildings nearby. When the 5 kW one has
     no place, the 1 kW one (Bergey Excel 1, 16.8 m tower, from Gál Timea's turbine table) is tried with the
     same rules for its own tower (25.2 m from the sides, nothing over 6.8 m within 150 m), 2026-12-04.
     Coming soon, and said so in the report: each country's distance rule. The expert's "blades at least 10 m above anything within 150 m" [S17] is used too (2026-12-04):
     nothing taller than 10 m within 150 m of the spot, or the report says the plot is too sheltered.
     The report says how the place was checked (both rules, what counts as an obstacle), and that each
     country's and town's own rules (distances from homes, roads and power lines, noise, permits) are coming
     soon (Gál Timea, 2026-12-04).
8. **Country and town rules for small wind (coming soon, decided with Gál Timea, 2026-12-04):** the rules
   (setbacks from the plot's sides, homes, roads and power lines; noise limits; permits) are stored by us per
   country (and town where known), each with its source. Updated **every month**, even though they rarely
   change, and uploaded to R2 like the other data. The report shows **the date of the rule itself** (when the
   law or local plan was adopted or last amended), not the date we read it: the same text may be read again
   for months. Romania first. Until then the report names the expert's rules and says the local ones are
   coming soon. To discuss with the team: who checks the sources each month.
9. **A home is always drawn (Gál Timea, 2026-12-04, app):** when the map does not have their building (a new
   house, a village the map has not reached), they draw it: "My building isn't on the map: I'll draw it",
   a rectangle dragged on the map, turned to lie as the map shows, with its floors (3 m each, also the
   answer to "how many floors"). It stands in `around` like a building of the map (`id` `drawn-home`,
   `drawn`, `corners`, `rotation`, `from` `person`), so the plot, the 3D home, the roof card, shade and
   wind work as for any other; the backend needs nothing new. Without a building of theirs, chosen or
   drawn, there is no going on: the roof's facing and size are no longer asked of anyone with a house.
   Since then (2026-12-04): up to three joined rectangles (one building), shown in 3D while drawn, its
   sides typed in, floors and height both required (at least 2 m a floor), the buildings and trees
   around the drawing read again, and the ones under it to be taken off before going on.
10. **Planned houses (coming soon, decided with Gál Timea, 2026-12-04, app):** under a drawn building the
    app asks "Is this house already built?". "Yes, it's built (it's just not on the map)" goes on;
    "Not yet, I'm planning it" shows "Planned houses: coming soon" and "Next" stays off, because the
    questions that follow are about what is used and paid now. For now only houses that stand are
    assessed. To come: an assessment of a planned house from estimated use (its size, floors, people,
    heating) instead of bills.
11. **What powers what now, and what to power (decided with Gál Timea and the engineer, 2026-12-04, app and
    backend):** "What do you power now, and with what?" gives, for each use (lights and appliances, cooking,
    heating, cooling, hot water, electric car, pool heating, water pump), what runs it today (`powers`:
    electricity, generator, solar panels, piped gas, gas bottles, firewood or charcoal, pellets, district
    heating, boiled on the stove, solar water heater, heat pump, by hand). Then "What would you like to power
    when you go green?" (`uses`), ticked from the first and changed freely (hot water or a car they do not
    have yet). The old "Where does the energy come from?" follows from `powers` (`sources`). Nothing is
    assumed any more about which source does what where `powers` is given (`report/Powers.java`): the gas
    bill's heating and hot water (Baseline), the cooking's fuel (OtherOptions), the fuel a solar water heater
    saves (SolarWaterHeater; KAN-349, 2026-12-20: all the sources said, in equal shares, and the page says so;
    a solar water heater already ticked is `ALREADY_HAS`, not offered again); answers from before keep the old
    assumptions. Gas bottles: a winter and a
    summer month only when they heat, otherwise one average month (sent as both). "Heating or cooling" is now
    "Heating"; cooling and pool heating are their own rows (pool: electricity, solar water heater, heat pump,
    piped gas or bottles). Still to come: cooling and pool heating in the calculations.
    A generator: "What does the generator run on?" (`generatorFuelType`: diesel / petrol / unknown) and "How much
    do you spend on the generator's fuel in a month?" (`generatorFuelPerMonth`) with the price of a litre or gallon;
    it counts in today's cost as its own line (`Energy.GENERATOR`). KAN-216 (2026-12-19): the litres become kWh of
    electricity as a range (petrol 1.0–1.3–1.6, diesel 2.0–2.2–2.4 kWh/l; unknown or older answers: petrol, with a
    note), the energy in the fuel is shown too, and the generator's electricity is added to the mains' for solar,
    wind and the ranking (`Baseline.homeElectricity`). Details and sources: docs/research/generator-fuel.md.
    Answers from before the fuel was asked keep the note that the generator is not counted.
    With the price of a litre (or a US gallon) of its fuel, the litres it burns a year are known too; the
    kWh they give wait for the engineer's figure (asked 2026-12-04).
12. Building step from the survey (Gál Timea, 2026-12-04): when the plot or flat was drawn, the type, floors
    and footprint come from the drawing. Only the people, whether there is a basement (its area is the
    footprint) and, under a roof that is not flat, the attic (70% of the footprint unless given, never more
    than the footprint) are asked: heated now, to be heated, or not. `area` is what is heated now;
    `areaWanted` what is to be heated with green energy (shown on the situation page; not yet used for
    sizing the heat pump). **KAN-215 (2026-12-19):** the app also sends `livingM2`, `cellarM2` and `atticAreaM2`.
    The floor over an unheated basement takes the engineer's TABULA factors with Fx 0.6 (`HeatDemand.floorFactor`;
    ceiling not known = not insulated; app periods average the table rows they span); a heated basement counts at
    0.6 of its m², a heated attic in full. A basement or attic *wanted* heated is added to the heat pump and boiler
    pages on both sides: its heat on top of today's, and today's cost and CO₂ as if today's heating heated it too
    (`WantedHeat`); the page says so. Engineer's answers: docs/expert/2026-12-basement-attic-new-uses-engineer-answers.pdf.

13. **Wall and roof insulation in more detail (Gál Timea, 2026-12-05, app):** the insulation step asks where it
    is (wall: outside, inside, within the wall; roof: in the slope, on the attic floor, both; or none, not known),
    how thick in mm (up to 50, 50–100, over 100), and what it is made of (rock or glass wool, white or graphite
    polystyrene, PUR/PIR, cellulose, wood fibre, traditional, not known). A switch reads the thickness as the
    R-value printed on US packs (R-13, R-19, R-30, R-38 or another number) instead; then no material is asked.
    Houses also see the roof's area from the drawing and may change it (`roofM2`). The levels still go to the
    backend as before (`wallInsulation`, `roofInsulation`); an R-value is turned into a level with
    1 R(US) = 0.1761 m²·K/W and mineral wool's λ ≈ 0.04 W/m·K (50 mm ≈ 1.25, 100 mm ≈ 2.5 m²·K/W).
    The new fields (`wallPlace`, `roofPlace`, `wallMaterial`, `roofMaterial`, `wallByR`, `roofByR`, `wallR`,
    `roofR`, `roofM2`) are sent but not yet used. **For the engineer (Tuesday):** λ of each material, U from
    thickness and material or from the R-value, attic floor vs slope when the attic is heated, and the roof
    area in the heat loss.
    Until then the app shows the roof part as coming soon: its size, place and material are not yet counted
    in the assessment (Gál Timea, 2026-12-05).

14. **Flats and the drawn home on the "keep free" step (Gál Timea, 2026-12-05, app and backend):** nothing goes
    on a block's roof, so for a flat the roof is not offered as a place, not sized, not counted (rooftop solar
    is "no roof", the solar water heater does not use it) and cannot be kept free. A flat keeps free only its
    own walls and balcony (zones `flatWall`, `flatBalcony`), tapped on the drawn block, which shows what is
    around it. A drawn house shows itself on that step with its roof as drawn (no roof shape asked); its roof
    sides are front, back, left and right as seen from the nearest road (else from the south). A flat under
    10 m² is not refused but asked about ("is it really this small?") before going on; it is still worked
    out as 10 m², the least the backend takes.

15. **"Keep free" page by page on the drawing (Gál Timea, 2026-12-05, app and backend):** with the home drawn,
    the step shows one part per page, outlined and turned to: a house each side of its roof, then the yard; a
    flat each of its outer walls (two on a corner), then each balcony. Marking nothing leaves a part free.
    A roof side says what is on it: solar panels already there or a roof window (with their size) and a
    chimney only take their own place (`KeepWhy.panels`, `panelsW` × `panelsH`, left out as they are); "I
    don't want anything there" or "the rules forbid it" keep the whole side free. A flat's wall or balcony is
    kept free whole or in part (a rectangle tapped on the wall, or a side of the railing), with a reason; the
    app sends them as `flatKeeps` and sums them up in the zones `flatWall` / `flatBalcony`. An "i" on each
    page explains this.
    With the plot or flat drawn, the "How big are these places?" step is not asked: the roof comes from the
    drawing, a house's garden is its plot less the house (all free unless the last step keeps a part free), a
    flat's garden is its own yard as drawn, or none.
    "Where do you have free room?" is no longer asked either: the places follow the drawing (a house its
    roof and garden, a flat its own yard, a balcony when drawn; not drawn: "not sure", sizes asked), and the
    last step marks where nothing should go.

16. **Wall material in everyday words (Gál Timea, 2026-12-05, app):** nine groups (brick, aerated concrete,
    concrete blocks, panel/concrete, stone, earth, wood, metal sheet/container, straw/bamboo/reed), mixed and not
    known, each named as people say it in that language (BCA in Romanian, Ytong in Hungarian) with other names
    under it. The list opens under its field with a search that also finds the names in every language and
    brand or everyday words ("cellet" finds aerated concrete); currencies use the same list. Marked "coming
    soon": the material is not yet counted in the assessment.

17. **Own building: wall height, the roof apart (Gál Timea, 2026-12-05, app):** the height asked for one's own
    building is to the eaves ("wall height, without the roof"), with a small picture (green: asked; grey: the
    whole height a map gives) and a note when the height came from the map, which is mostly to the ridge. Such
    a height is taken less the roof's rise (half the building's short side × tan of the pitch) until the person
    types their own; the red post on the map goes to the eaves. A house's balcony can be as long as the wall
    it is on (whole metres up to that length, and the full length).

18. **Doors (Gál Timea, 2026-12-05, app):** a step after the windows. Outer doors: how many (1, 2, 3 or more),
    what they are like (old wood, new insulated, metal not insulated, large glass, not known) and whether a
    porch or closed hall is before the front door; inner doors: only those to unheated parts (basement, attic,
    garage, stairwell). Sent as `outerDoors`, `doorKind`, `porch`, `innerDoors`; marked "coming soon", not yet
    counted. For the engineer: U-values of each door kind, and how much a porch saves.

19. **Report rows completed (Gál Timea, 2026-12-05):** heat pump and boilers show the heat delivered a year;
    "bought again" on the boilers, the balcony set and the solar water heater, and payback, money after 20 years
    and CO₂ on micro-hydro, say "coming soon" until the engineer's figures. A new page, after the option pages,
    for charging the car (driving, where charged; the share from one's own system and the cost of 60 km today
    and with the system coming soon) and for pumping water (source, lift, water a day, a tank for 3 days rounded
    up to 100 L, the pump's electricity from its power and hours; the pump and panels coming soon).

20. **Report layout (Gál Timea, 2026-12-05):** no sensitivity page any more (its code stays, unused). The
    assumptions table has the parameter and the value only. Data and model sources list the map layers (solar,
    wind, rivers, protected areas, biomass, ground temperature, climate); the other data (Ember, World Bank,
    IPCC, prices, expert parameters) are named in one line under it, as their licences ask. No half-empty pages:
    a section goes on under the one before (`ReportHtml.FLOW`) when at least half a page is still free (an
    unsplittable empty 121 mm block, `.gate`), otherwise it starts a new page; each ranked option always starts a
    new page. A table is never split over pages, and its title goes with it (`ReportHtml.keepTables`).

21. **More exact shade, plain words (Gál Timea, 2026-12-07; needs engineer approval).** The report stays in
    plain words for lay users, but the calculations behind it must be exact. Missing today, by importance:
    1. **Electrical effect of partial shade.** Today's loss (`calc/Shading`) is irradiance-only, the *lower
       bound*; the report only warns (`WARN_SHADED`, over 40% shaded). Count it: with a string inverter a partly
       shaded string loses more (cells in series, bypass diodes). Report in plain words, both ways, e.g. "with
       an ordinary setup about 12% is lost to shade, with an optimiser on each panel about 6%", plus that
       optimisers cost more and to ask the installer. Savings and payback use the string-inverter
       (conservative) value; open question for the engineer: which value the ranking uses.
    2. **Virtual panel layout on the roof** (needed to make 1 exact): how many panels fit and where, 3
       bypass-diode sections per panel, which section is shaded each hour. Side benefit: leave out the most
       shaded part of the roof and say so plainly ("best to leave the north corner free").
    3. **Diffuse light hidden by tall neighbours** (about 1–2 points). The engineer said on 2026-12-03 not to
       count it; ask again, as the ray tracing already exists and it is cheap to add.
    4. **Trees by season.** Today 85% all year, as the map does not say whether a tree loses its leaves
       (engineer: 35–40% when bare). One question in the drawing ("Is this tree green in winter too?") would
       make winter output more exact. Ask the engineer again.
    5. **Optional: real weather in the hourly weighting.** Hours are weighed by a clear sky today; PVGIS hourly
       data would count, e.g., cloudy mornings. Smaller effect than 1–4.

    Not needed for lay users: TSRF, TOF, a detailed loss list. They are names and display only; the
    calculation already holds their base (orientation factor, PVGIS 14% general losses).

## Open items

- Coming soon (Gál Timea, 2026-12-05): land sizes as people give them where feet are used day to day
  (Nigeria, Kenya and other former British colonies): "plot" (e.g. 50 × 100 ft, a Lagos plot 60 × 120 ft),
  half plot and acre for the plot question; and a units choice "metric, but lengths in feet". Official
  papers there are mostly in m².
- For the expert: our judgements (30% fixed part of a small PV system, 15% inverter, hybrid +10%, battery
  and heat pump bands, solar water heater cover above 60%, 1,100 kWh/kWp reference, "garden or land" as the
  rural test, small wind €700–2,400/kW, the solar water heater's half fixed price, self-consumption shares
  used for wind, the ranking's maintenance, reliability and site-fit tiers), and the drawing estimates.
- Protected areas: OpenStreetMap outside Europe may miss areas (the report says so). Water-protection zones
  and drilling rules have no map: only a note.
- Zimbabwe: fixed 2026-12-03, the rate is under ZWG (ZiG), as the World Bank's rate is; the app offers USD
  first and ZWG in the list. A Java runtime older than the ZiG does not know "ZWG": the assessment then says
  "unknown currency" (Render's eclipse-temurin:21 image is recent).
- The R2 copy of `data/electricity-co2.csv` "rejected at start-up (Unexpected header: <html>)": that exact
  message is also what `CalcDataTest` provokes on purpose ("<html>error</html>"), so it may have been read from
  a test run. To check in the Render log after a start: the line "Calculation data: …".
- Climate data: rerun "Build climate data (NCAR, no account)" once a year.
- Fonts: no Chinese, Japanese, Korean, Arabic or Hindi letters in the PDF yet. Left for the translation of the
  report: the report is English until then, a font with Chinese, Japanese and Korean letters is many MB (the server has 512 MB), and Arabic and
  Hindi also need text shaping that openhtmltopdf does not do by itself.
