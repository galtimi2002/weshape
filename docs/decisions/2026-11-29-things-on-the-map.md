# Things the map does not show: asked first, several of them

Decided with Gál Timea, 2026-11-29. First step towards measuring the plot and a 3D house.

- **Order:** "Is there something new at your place that isn't on the map yet?" now comes right
  after the place, over its map, before every other question (it was the last).
- **Several things:** each is marked on its own (a double click on the map), with what it is:
  a building (garage, extension, shed), a pool, a tree, or something else. One tree is one mark
  with its own height; after a complete thing, the next double click starts a new one, offering
  the same kind and tree height again (five trees: five double clicks). A list shows every thing
  with "Change" and "Remove"; "Add something else" starts one more.
- **Heights in bands:** a tree under 5 m, 5–10 m, 10–20 m, over 20 m; a building 1, 2 or 3+
  floors. Buildings, pools and other things keep their size (small / medium / large, m², or an
  outline drawn on the map) and, for a building or something else, whether panels could go on it.
- **Saved only, for now:** the report does not use them yet. Shade on the roof and on a turbine
  from the trees and buildings, and the 3D house from the satellite image and the person's own
  roof editing, come in later steps.

Data: `things` (each with the `new…` fields of the question, plus `newFloors`) and `editing`.
An answer saved before keeps its one thing as the first; "trees" reads as one tree. The backend
checks each thing (`AnswersCheck`, `things[i].…`) and still accepts the one thing of an old app.
The app's texts: 8 new keys in all 59 languages (`tool/translations.py`, which is again the
source of the generated files: the earlier report and upkeep changes were carried back into it).
