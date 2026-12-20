---
title: "What we count from the drawing"
subtitle: "Approved version · reviewed by the engineer on 3 December 2026"
---

# What we count from the drawing

How WeShapeEnergy uses the assessment's 3D drawing: the planes of the roof, where a flat is in
its block, the balcony, and the shade from the buildings and trees around. First written by
Gál Timea on 30 November 2026; reviewed by the engineer on 3 December 2026. **This is the
approved version:** every value below is the one now used in the code.

**Key.** *[Engineer]* marks a value the engineer set or changed in the review. *[Approved]* marks
one of our estimates that the engineer accepted. Figures with a source come from the literature or
from PVGIS (the European Commission's solar data). Where there is no drawing (an older assessment,
no building chosen), everything is worked out as before, without it.

The engineer's annotated review is kept as it came back:
`docs/expert/2026-12-drawing-calculations-engineer-answers.pdf`.

## 1. The planes of the roof (rooftop solar)

Code: `calc/RoofPlanes.java`, `calc/KeptFree.java`; used by `report/RooftopSolar.java`.

**Input:** the building's outline from the map (or as the person corrected it), the roof's shape
(gable, hip, flat), its pitch (low 15°, medium 35°, steep 45°; 35° when not given *[Approved]*),
and what stands on the roof (chimney, roof window, dormer, other) with its place.

**Steps**

1. The outline is turned into metres round the middle of its corners (1° of latitude = 111,195 m;
   longitude times the cosine of the latitude). The footprint is the outline's area.
2. The ridge runs along the longer side of the smallest rectangle round the outline.
3. The planes:
   - gable: two halves, each half the footprint, facing away from the ridge on each side;
   - hip (one pitch): a triangle at each end of W²/4 (W the rectangle's shorter side), the rest
     split between the two long sides, scaled to the outline's area;
   - gambrel (a barn roof, added 3 December 2026): on each side a steep lower slope (60°) over 40% of the
     half-width and a shallow upper one (30°) *[Engineer, 3 December 2026]*; the panels go on the two upper
     slopes only, as the steep lower ones are nearly walls; something standing low on them takes no panel room;
   - Dutch gable (added 3 December 2026): a hipped roof whose ends rise over half of the half-width, with a
     small gable above them *[Engineer, 3 December 2026]*: each end is a trapezoid e × (W − e), e = W/4, the
     two sides take the rest;
   - flat: one plane; the panels stand on racks **tilted 25° toward the equator** *[Engineer]*
     (south in the northern hemisphere).
4. A plane's true (sloping) area = its share of the footprint ÷ cos(pitch).
5. **A 0.5 m strip is kept free along every edge of a plane** *[Engineer]*: of a plane of
   length L and depth D (along the slope), (L − 1) × (D − 1) is used.
6. What stands on the roof is taken off the plane it stands on, with **1 m kept free round it**
   *[Engineer]*: roof window 1.0 × 0.8 m → 3.0 × 2.8 = 8.4 m², dormer 1.5 × 1.5 m → 3.5 × 3.5 =
   12.25 m², other 0.8 × 0.5 m → 2.8 × 2.5 = 7.0 m²; a chimney 2 m² *[Approved]*.
7. The way a plane faces: within 22.5° of south is south, to 67.5° south-east/west, to 112.5°
   east/west, to 157.5° north-east/west, beyond that north.
8. Planes facing the same way form a group (both halves of an east–west gable together). The group
   that makes the most in a year is used: area × the factor of its way.
9. A roof area the person typed scales the planes. The "keep free" step still applies; a chimney is
   not taken off twice.

| Facing | Factor against south *[Approved]* |
|---|---|
| south | 100% |
| south-east / south-west | 90–97% |
| east / west | 75–85% |
| north-east / north-west | 55–65% |
| north | 40–55% |
| flat | 85–88% |

**In the southern hemisphere north and south swap** (north is best there), and **below 15° of
latitude** the way a roof faces barely matters, so every way counts the same *[Engineer]*
(`calc/SolarPv.java`).

**Example.** A 10 × 6 m house, 35° gable, ridge east–west: two planes of 30 ÷ cos 35° = 36.6 m²
each, 10 m long and 3.66 m deep, one facing south, one north. The south plane is used. With the
0.5 m edge strip: 9 × 2.66 ≈ 24.0 m²; a roof window on it takes another 8.4 m², leaving 15.6 m².

**Simplification:** on an L-shaped house one roof covers the whole footprint *[Approved]*.

**In the app** (from 3 December 2026): with a drawn roof the sizes step no longer asks its size and the way it
faces. It shows what was worked out here, "From your drawing": the shape and pitch, the way the ridge runs,
the side the panels go on and the room for them, with a small picture from above (`roof_summary.dart` does the
same working as `RoofPlanes`). "Not right? Fix it on the drawing" goes back to the 3D step.

**Not from the drawing:** a flat (no roof of its own) and older assessments keep the old buttons
(small 30, medium 60, large 100 m²) and the direction given by hand.

## 2. Where a flat is in its block (heating)

Code: `calc/FlatPosition.java`; used by `report/Baseline.java`.

The heating classes (kWh per m² a year, by when the home was built) are measured on houses. A
flat meets the outside less: there are heated flats beside, above and below it. So we work out
what share of a house's heating, same size and age, the flat needs.

**Where the heat goes:** a flat is always in a block of flats, so we use the engineer's
**block-of-flats row** (TABULA German example, see the engineer's additions below) *[Engineer]*:

| Where | Share | What the flat keeps |
|---|---|---|
| fresh air (airing, gaps) | 22% | all of it |
| windows | 24% | its drawn windows' share of the floor against a house's usual 15% *[Approved]*, at most twice that; without drawn windows, the usual share. The floor is the flat's real area from the contract when given, else A × B (KAN-346, 2026-12-20) |
| walls | 40% | outside wall length ÷ 2 × (A + B); a flat: A, a corner flat: A + B |
| roof | 7% | only on the top floor |
| floor | 7% | only on the ground floor |

**Limits:** never less than 35% of the house *[Approved: unheated stairs, a neighbour away]* and
never more than the house.

**How we know:** a corner flat when it was put at the end of its wall, or has a window or balcony
on the corner side; the top floor when its level reaches the block's levels; the ground floor when
it is on the ground floor.

**Example.** A 10 × 8 m flat on a middle floor with 6 m² of windows:
22% + 40% × 10/36 + 24% × (6/80 ÷ 0.15) = 22 + 11.1 + 12 ≈ **45%** of the same house's heating.
As a corner flat on the top floor: 22 + 40 × 18/36 + 12 + 7 ≈ **61%**.

**Not rectangular (KAN-346, decided with Gál Timea, 2026-12-20):** A and B are the flat's largest length
and width, and its real floor area is asked apart. The windows are weighed against the real area: 6 m² on a
60 m² L-shaped flat is 10%, not 7.5% of 80 m². The walls stay against a house on A × B, as where the missing
corner is (inside, or a recess in the outside wall) is not known.

**Where it counts now:** where the heating has to be estimated from the building because the gas
bills do not show it (only summer bills, say).

## 3. The balcony's direction and length (balcony solar)

Code: `report/BalconySolar.java` (the wall's direction: `calc/RoofPlanes.wallAzimuth`).

1. The outline is turned into metres and ordered the way the app numbers the walls
   (anticlockwise).
2. The balcony wall faces outwards, square to the wall, away from the building (0° north,
   90° east, 180° south, 270° west).
3. With two balconies (a corner flat), the one facing nearer the sun's side (south in the north,
   north in the south).
4. PVGIS is asked for an upright panel facing exactly that way (in PVGIS 0 = south, 90 = west,
   −90 = east).
5. **Panels:** two from a 3 m balcony, one below, **and never more than the country's plug-in
   limit allows** *[Engineer]*: the panels may be at most 10% over the inverter, so with 430 W
   panels 800 W allows two and 600 W allows one. Switzerland and the Netherlands 600 W, elsewhere
   800 W (sources: `docs/research/plug-in-limits.md`).
6. The report shows the direction as one of eight (south-west, say).

**Level height: 3.0 m** *[Engineer: the EU average is 2.9 m]*. It places the balcony's height for
the shade, gives a building's height from its levels, and is used by the app's drawing and help
text (in all 59 languages).

**Not from the drawing:** with no balcony drawn, the old answer (south / north / east–west) and
the size button stay.

## 4. Shade from the buildings and trees around

Code: `calc/SunPath.java` (the sun's place), `calc/Shading.java` (the shade),
`report/DrawnScene.java` (what is around), `report/ShadeSection.java` (the report);
used by `RooftopSolar` and `BalconySolar`. From PVGIS: `PvgisClient.fetchDiffuseShare` (MRcalc, Kd).

**What can shade:**

- the map's buildings, with the height given or estimated, less those pulled down;
- the map's trees (8 m without a height *[Approved]*), less those cut;
- what the person marked new: building, other (2 m), tree, a row (a tree every 5 m), a group;
  tree heights 4 / 7.5 / 15 / 22 m *[Approved; a tree register should be used where one exists:
  later]*;
- for a balcony, the own building too (the other wing of an L-shaped house, say).

A building is an upright block on its outline. **A tree's crown is a cylinder of radius 0.3 × its
height (at least 1.5 m, no upper limit), from 25% of its height to the top** *[Engineer]*; the app
draws it the same way. **A crown holds back 85% of the direct light** *[Engineer: about 85% in
leaf, 35–40% when bare]*; through two crowns 1 − 0.15² ≈ 98%; a building 100%. Trees are taken as
in leaf all year (Gál Timea's decision: the map does not say whether they lose their leaves).
Nothing beyond 250 m *[Approved]*: PVGIS already counts the far hills.

**Where it is measured:** on the chosen roof plane a check point about every metre (fewer on a big
roof, about 40 at most) *[Approved]*, on the roof's surface; on a flat roof with the panels at
their 25° rack tilt. For a balcony one point 0.8 m in front of its middle, 1 m over its floor
*[Approved]*.

**The working**

1. The sun's path: every hour of every day of the year, its height and way by solar time
   (12 = noon) *[Cooper 1969; Duffie & Beckman]*. In Cluj at noon about 67° in summer, 20° in
   winter.
2. An hour's weight: the clear sky's direct light at that height *[Meinel & Meinel:
   1353 × 0.7^(air mass^0.678)]* × how squarely it falls on the panel. With the sun behind the
   panel, the hour does not count.
3. In shade or not: whether the line from the point to the sun passes through a building or a
   crown. A building takes all of that hour's direct light at that point, a crown 85%.
4. Each month: the share of the direct light held back (weighted over points and hours).
5. Only direct light is lost; the sky's diffuse light stays. The diffuse share each month comes
   from PVGIS (Kd, for the place, over many years); **without it 45%** *[Engineer: 0.45–0.5 in a
   temperate climate]*.
6. The direct share on the panel is not level ground's: the panel faces the low winter sun (Rb, the
   direct light on the panel against on the ground, from the same clear hours) and sees only part of
   the sky ((1 + cos tilt) ÷ 2). Direct share = (1 − Kd) × Rb ÷ ((1 − Kd) × Rb + Kd × (1 + cos tilt)
   ÷ 2).
7. The month's loss = the direct share on the panel × the direct light held back; the year's =
   the months', weighted by each month's production (PVGIS). The panels' yearly output is lowered
   by it.
8. **When more than 40% of the year's direct light on the panels is in shade, the report warns in a
   box** *[Engineer]*: a partly shaded string can lose more than this; optimisers or
   micro-inverters, or leaving the shaded part free, help.

**In the report** (rooftop and balcony pages, "Shade from what is around"): the year's loss, what
shades most (what, how far, which way, how high), and a bar a month: the share of the direct light
shaded and the hours a day the middle of the panels is in shade. The monthly production chart takes
each month's own shade (more in winter).

**Checked two independent ways**

| Method | Result |
|---|---|
| Horizon method (test): from the middle of the roof, how high the buildings reach in every direction (each degree); an hour is shaded when the sun is under that horizon. | within 1 percentage point of the main working, month by month |
| PVGIS (live test, `ShadeAgainstPvgisLiveTest`): the same horizon given to PVGIS ("userhorizon"), its output compared with an open horizon (Cluj, 35° south roof, buildings to the south). | ours within 3 percentage points of PVGIS. This check found that the direct share must be the panel's, not level ground's. |

The live test uses buildings only: a PVGIS horizon blocks the sun completely, so it cannot show a
crown that lets 15% through.

**Example.** A 10 × 6 m house in Cluj, its south half, a 20 m high, 20 m wide block 15 m to the
south: in December about 74% of the direct light is shaded, from April to August none. Over the
year about 13% of the production is lost with a Central European diffuse share from PVGIS.

**Not counted**

- A tall block also hiding part of the sky's diffuse light: the real loss may be about 1–2 points
  higher. **No factor is added for it** *[Engineer]*; PVGIS does not count it with a horizon
  either, so the two compare.
- The larger electrical loss of a partly shaded panel (in a string without optimisers): covered by
  the warning over 40%.
- Neighbours' heights from the map are often estimates; exact where the person typed them.

## 5. The engineer's review (3 December 2026)

Blue in the engineer's PDF = fine, kept; red = changed or added (Gál Timea: the red is what
matters).

| # | Our estimate | Engineer | Now in the code |
|---|---|---|---|
| 1 | Fresh air: 20% of a house's heat loss | fine for blocks (22%); houses: see the additions | 22% (block row) |
| 2 | Walls / roof / floor: 55 / 27 / 18% of the rest | fine for blocks; houses: see the additions | 40 / 7 / 7% (block row) |
| 3 | A house's windows: 15% of its floor | fine for blocks (windows 24%); houses: see the additions | 24% of the loss; drawn windows still against 15% of the floor |
| 4 | A flat gets at least 35% of the house's heating | fine (estimate, no source) | kept |
| 5 | Height of a level: 4 m | **3.0 m** (EU average 2.9 m) | 3.0 m, backend and app |
| 6 | Pitch 15 / 35 / 45°; 35° when not given | fine | kept |
| 7 | 0.3 m kept free round what is on the roof; a chimney 2 m² | **0.5 m from edges; 1 m round roof windows and vents** | 1 m round everything on the roof; 0.5 m edge strip on every plane; chimney 2 m² |
| 8 | Facing factors against south | fine at mid-latitudes; **swap N/S in the southern hemisphere; little effect below 15°** | already so in the code |
| 9 | Flat roof: panels tilt 20° | **5–10° for east–west pairs; about 25° if south-facing** | 25° toward the equator |
| 10 | L-shaped house: one roof over the whole footprint | fine | kept |
| 11 | Balcony shade point: 0.8 m in front, 1 m over the floor | fine | kept |
| 12 | Two panels from a 3 m balcony, one below | **2 panels; cap by the plug-in limit** | capped: 800 W → 2 panels, 600 W (CH, NL) → 1 |
| 13 | Crown radius ¼ × height (1.5–4 m), from 35% of the height | **radius 0.3 × height; crown from 0.25 × height; lift the 4 m cap** | 0.3 × height (min 1.5 m, no cap), from 25% |
| 14 | Tree heights 8 m (map), 4 / 7.5 / 15 / 22 m (marked), a row every 5 m, other 2 m | fine (no source); use a tree register where one exists | kept; tree register later |
| 15 | Trees shade fully all year | **35–40% shade when bare, about 85% in leaf** | 85% all year (in leaf) |
| 16 | Diffuse share 40% when PVGIS cannot be reached | **use irradiation data; fallback 0.45–0.5 temperate, 0.2–0.3 arid** | PVGIS first, as before; fallback 45%; arid not yet told apart |
| 17 | Nothing beyond 250 m | fine | kept |
| 18 | Check points about every metre, about 40 at most | fine | kept |
| 19 | Not counted: diffuse hidden by a tall block (+1–2 points), electrical loss of partly shaded panels | **no factor; warn if over 40% of modules shaded** | no factor; report warns over 40% shaded |

**Not yet in the code:** the arid-climate fallback (0.2–0.3: the app does not yet tell climates
apart), a tree register, and the house rows below (a detached house's heating is not split by
them).

## 6. The engineer's additions

### Where a house's heat goes, by building type and year built

Share of the whole heat loss, in %. Thermal bridges are counted in the walls; rows may not add to
exactly 100 because of rounding.

| Building | Fresh air | Windows | Walls | Roof | Floor | Middle-floor flat |
|---|---|---|---|---|---|---|
| Block of flats, 3 storeys (TABULA German example) | 22 | 24 | 40 | 7 | 7 | – |
| Detached house, up to 1900 | 11 | 12 | 54 | 15 | 8 | 33% |
| Detached house, 1901–20 | 11 | 11 | 57 | 14 | 8 | 33% |
| Detached house, 1921–45 | 11 | 10 | 56 | 15 | 8 | 33% |
| Detached house, 1946–60 | 12 | 11 | 47 | 20 | 9 | 32% |
| Detached house, 1961–75 | 12 | 11 | 50 | 19 | 9 | 32% |
| Detached house, 1976–90 | 21 | 11 | 43 | 18 | 8 | 39% |
| Detached house, 1991–2005 | 26 | 13 | 42 | 11 | 7 | 46% |
| Detached house, after 2005 | 36 | 14 | 38 | 7 | 4 | 55% |

Block row: calculated from the worked example in the TABULA calculation method (507 m² of windows
on 3,129 m² of floor, 16%). House rows: the Italian TABULA brochure's example houses (real floor
area, volume, surface-to-volume ratio, 2 heated floors, U-values from their cards). Sourced
settings: windows 12.5% of floor (TABULA Italy report); unheated attic from 1991 (brochure cards);
infiltration 0.40 (TABULA table 4, class "high", from the UK stock airtightness baseline); thermal
bridges 0.10 (TABULA example). Not sourced: roof and floor each taken as half the floor area. Use
the house rows only for a detached house; for a house the window share is 10–14%. "Middle-floor
flat" is the share of the house's heating for a 10 × 8 m flat with 6 m² of windows; it is below 35%
up to 1975, so the 35% minimum applies there.

### How much window type matters

Source S6 (window U-values; see our expert input answers). Heat loss is relative to single glazing.

| Window type | U-value, whole window (W/m²K) | Heat loss vs single glazing |
|---|---|---|
| Single glazing | 4.5–5.8 (use 4.8) | 100% |
| Older double glazing | 2.5–3.3 (use 2.8) | about 55% |
| Newer double, low-e coating, gas fill | 1.1–1.6 (use 1.3) | about 25% |
| Triple glazing | 0.6–1.0 (use 0.8) | about 15% |

S6 also says windows can cause up to about 40% of the heat loss in a poorly insulated home. That is
a consumer-advice statement without a method, so treat it as an upper bound.

## 7. A small wind turbine's spot on the plot (added 3 December 2026, not reviewed yet)

`calc/TurbineSpot.java`, used by `report/OtherOptions.roomOnPlot`. Decided with Gál Timea.

1. Two turbines, from the turbine table Gál Timea gave (2026-12-03): the expert's 5 kW one on a 20 m tower
   (rotor 5.6 m), tried first, and a 1 kW one (Bergey Excel 1) on a 16.8 m tower (rotor 2.5 m) when the 5 kW
   one has no place (Gál Timea, 2026-12-04). The rules below are worked out for each with its own tower.
2. It is kept **1.5 × the tower height** (30 m for the 20 m tower, 25.2 m for the 16.8 m one) from every side of the plot: the expert's rule, "setback about
   1.5× tower height" [S17] (expert input v2, sections 5 and 10). Each country's own rule is **coming soon**;
   the report says so.
3. Spots on a grid over the drawn plot are tried (a 400th of the plot's longer side, at least 0.25 m): inside
   the plot, on the free part of the garden (all of it, or only the parts drawn as free), not on the house.
   For each, the distance to the nearest side; the turbine fits when the farthest one is at least its setback.
   So the plot's shape counts, not only its m²: a 20 × 200 m plot (4,000 m²) gives only 10 m, while an
   80 × 80 m plot gives about 40 m.
4. The spot must also be clear: nothing within **150 m** taller than the tower less **10 m** (10 m for the 20 m
   tower, 6.8 m for the 16.8 m one), the expert's "blades at least 10 m above any obstacle within 150 m" [S17] (US DOE Energy Saver: the
   turbine "30 feet above anything within 300 feet"). Counted: the buildings and trees the map shows that are
   still there (with the heights the person gave), what they marked new, and their own building; for a tree,
   from its crown. When every spot far enough from the sides fails this, the report says the plot is too
   sheltered. Only what the map shows round the home is known; the report asks to check on site.
5. Without a drawn plot and its free part (a block of flats, an older assessment), the earlier rule stays:
   about 4,000 m² of open land (US DOE Small Wind Guidebook: at least 1 acre).
6. When the 1 kW turbine is shown, the report says why the 5 kW one does not fit. When neither has a place,
   it says how far the 5 kW one must stand (or what is too tall), and that the 1 kW one does not fit either.
   Its yearly kWh and price are worked out as for the 5 kW one (17% capacity factor, €700–2,400 per kW).

The wind itself is unchanged: the expert's 4.5 m/s ("possible") and 5.5 m/s ("good") at a 20 m tower, after
the factor for the surroundings.

---

The approved PDFs are made from this file: `docs/drawing-calculations-approved-EN.pdf` and
`docs/drawing-calculations-approved-HU.pdf`.
