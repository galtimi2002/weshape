# Building heights around the place (2026-11-29)

Timi: every building within a distance can shade the panels (roof or balcony), so each one shows
a suggested or real height and the person corrects it if it is wrong. Heights are in exact metres.

- The app reads the buildings at the place and within 50 m from the map (Overture).
- Each gets a height: the map data's height; else its floors × 3 m + 1.5 m roof; else typical for
  its size [our estimate]: under 30 m² 3 m, under 250 m² 7 m, else 10 m.
- Heights are written on the map; a tap on a building (or its row) picks it, and its height can be
  typed. A typed height is kept (`from: person`) even when the map is read again.
- A new building marked by the person has its height in metres (`newHeightM`) instead of floors.
- Saved in the answers as `around`: `id`, `main`, `areaM2`, `outline`, `heightM`,
  `from` (`map` | `typical` | `person`). The backend checks the height (above 0, up to 500 m) and
  `from`; a missing `around` is fine.
- The question now covers everything that casts shade. The shade calculation (roof, balcony,
  wind) and the 3D house come later; for now this is only saved.
