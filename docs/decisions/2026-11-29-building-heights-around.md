# Building heights around the place (2026-11-29)

Gál Timea: every building within a distance can shade the panels (roof or balcony), so each one shows
a suggested or real height and the person corrects it if it is wrong. Heights are in exact metres.

- The app reads the buildings at the place and within 50 m from the map (Overture).
- Each gets a height: the map data's height; else its floors × 4 m (Gál Timea); else typical for
  its size [our estimate]: under 30 m² 3 m, under 250 m² 7 m, else 10 m.
- Heights are written on the map; a tap on a building (or its row) picks it, and its height can be
  typed. A typed height is kept (`from: person`) even when the map is read again.
- A new building marked by the person has its height in metres (`newHeightM`) instead of floors.
- Saved in the answers as `around`: `id`, `main`, `areaM2`, `outline`, `heightM`,
  `from` (`map` | `typical` | `person`). The backend checks the height (above 0, up to 500 m) and
  `from`; a missing `around` is fine.
- The question now covers everything that casts shade. The shade calculation (roof, balcony,
  wind) and the 3D house come later; for now this is only saved.

Update (Gál Timea, same day): people do not know heights in metres, but they can count the rows of
windows. Each building has "Levels" next to its height: levels × 4 m. Typed metres that no longer
match the levels replace them. A line says plainly that the heights are estimates to check.
Satellite pictures are taken from above and show no windows, so the app does not read floors
from them; per-building heights from EU satellite data (JRC DBSM) or an AI on street photos may
come later.

Update (Gál Timea, same day): trees already on the map show too. The backend reads the single trees
(OpenStreetMap natural=tree) within 50 m through the Overpass API (`/api/v1/trees/near`, cached,
no trees when Overpass cannot be reached; switched off in tests). Each joins the list after the
buildings as "Tree n" with a height: its height tag in metres, else 8 m [our estimate]. On the map
a tree is a small crown (5 m wide) raised over its trunk in 3D, labelled with a tree icon.
The tree height options are now singular (one tree each), e.g. "Magas", not "Magasak".

Update (Gál Timea, same day): trees in 3D and rows of trees.
- A tree is drawn as a trunk and a round crown (Gál Timea picked the round look over blocks and cones).
  The map has no round 3D shapes, so the crown is eight thin round slices stacked like a ball;
  no extra 3D library. Height = the tree's height; the crown is the upper two thirds.
- A single tree is only a point: "Draw around it on the map" is offered for a row of trees
  (new kind `treeRow`), not for one tree. A row needs its height band and an outline drawn
  around it; in 3D its trees stand every 5 m along the middle of the outline. Trees can also be
  marked one by one with "A tree".
- A marked tree stands in 3D as soon as its height band is set (the middle of the band: 4, 7.5,
  15 or 22 m). Tapping it on the map opens it again.
- Next (agreed): trees already standing there but not mapped, read from the satellite-based
  canopy height map (Meta & WRI, 1 m), for the person to check.

Update (Gál Timea, same day): trees that stand there but are on no map (Strada Zorilor 37, Cluj:
the yard trees are visible on satellite pictures, not in OpenStreetMap). The backend now also
reads the Meta & WRI canopy height map, version 2 (2026, CC BY 4.0; open S3 bucket
`forests/v2/global/dinov3_global_chm_v2_ml3/chm/<zoom-10 quadkey>.tif`: cloud-optimised
GeoTIFF, Web Mercator, about 1.19 m per pixel, 8-bit heights in metres, DEFLATE, 512-pixel
blocks; checked on 1203202013.tif, 65 MB, of which only the header and a few blocks are read).
- Tree tops: points at least 3 m high that are the highest within 2 m; of two closer than
  3.5 m only the taller stays; none on a building outline; within 50 m.
- A mapped tree and a tree top within 4 m are one tree; a mapped tree without a height takes
  the tree top's. Each satellite tree shows "from the satellite picture" and can be corrected.
- Google's satellite pictures are not used: their terms do not allow it.

Update (Gál Timea, same day): only sources whose terms allow this app's use.
- OpenStreetMap trees through the public Overpass server: off by default (TREES_ENABLED=false).
  The OSM data itself may be used commercially (ODbL, with credit), but the public server asks
  commercial users to run their own or pay. Trees now come from the canopy height map
  (CC BY 4.0, commercial use allowed with credit), shown in the map's corner.
- Checked the other live services: OpenFreeMap map tiles (free, commercial use allowed, credit
  added by MapLibre), Photon address search (public API may be used by projects, fair use, it
  throttles heavy use), PVGIS (European Commission, free reuse with credit), World Bank API
  (CC BY 4.0), Overture buildings (open licences, with credit). Google imagery: never used.

Update (Gál Timea, same day): the address search moves from the public Photon server (fair use, no
guarantee) to Geoapify, whose free plan explicitly allows commercial use with credit
(3,000 requests a day; paid plans above). The backend asks Geoapify (`/api/v1/places/search`,
`/reverse`, `/country`, signed in, cached) so the key (GEOAPIFY_KEY, set on Render and in
application-local.yml, never in git) never reaches the browser; the answers keep the shape the
app already read. The map's credits always show "Powered by Geoapify".

Update (Gál Timea, same day): when the address search cannot answer (the day's limit reached, a
refused key, an error), people see "The address search is not available right now. We are
already working on it; until then, click your place on the map." (59 languages), and the team
gets an email, at most one per kind of incident every 6 hours: "[WeShapeEnergy] Address search
limit reached", with the link to choose a paid Geoapify plan. Sent over SMTP from Gál Timea's Gmail
(app password; MAIL_USERNAME, MAIL_PASSWORD, ALERT_EMAIL on Render, never in git). Without
those settings the incident is only logged; the mail health check is off so the service stays
healthy.

Update (Gál Timea, same day): how far buildings count. A fixed 50 m misses towers: a 60-storey
block shades from hundreds of metres. Now:
- Within 50 m: every building, all around (as before; also the ones to pick instead).
- Farther: a building counts if its shadow reaches, with the sun 15 degrees high (lower, panels
  hardly produce): shadow = height / tan 15 deg, about 3.7 x the height (7 m house: 26 m;
  30 m block: 112 m; 200 m tower: 746 m), and only on the side the sun comes from (north of the
  tropics: east through south to west; south of them, the other half; in between, all around).
- Height for this: the map data's, else floors x 4 m, else typical for the size (3 / 7 / 10 m),
  as the app suggests. So unknown heights stay near; tall buildings mapped with a height or
  floors are found up to 1 km away (a second read of only buildings of 13 m or 4 floors and up).
- At most 60 near and 40 far buildings, nearest first.

Update (Gál Timea, same day): while the buildings and trees around load, the step says so
("Loading the buildings and trees around…", grey pulsing rows; on the map a "Loading 3D…"
badge) and waits: the question and Continue come alive once both reads are in. After 20 s,
or if the buildings cannot be read, a notice says the heights can be given later, and the
step goes on.

Update (Gál Timea, same day):
- Only trees taller than 3 m count (canopy tree tops from 4 m; lower ones are bushes).
- The trees are one line, "Trees (n) · 4–15 m", opened to see and correct them one by one
  (it opens by itself when a tree is picked on the map); the buildings stay row by row.
- "This is my building" shows on every building row (not only the picked one), so the guess
  from the place can be corrected at once.

Update (Gál Timea, same day): a row of trees is drawn as a line (press at one end, drag to the
other), its length is shown ("The row is about 21 m long"), and in 3D a tree stands every 5 m
along it, as tall as the height band picked. The button to mark one more thing just says "Add".

Update (Gál Timea, same day):
- "This is my building" is remembered by id (aroundMine, saved): the building stays theirs when
  the map is read again, even if another one is nearest the place; any other building can be
  chosen instead at any time.
- A drawing counts as soon as it is drawn: Continue does not wait for "Done" (Done is for
  adding more things); Continue while drawing keeps the drawing.
