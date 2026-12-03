"""Builds the protected areas for the report (Gál Timea, 2026-12-01): one newline-delimited GeoJSON of every protected
area polygon, with what the backend needs (ProtectedData.java), for tippecanoe.

Usage: python3 tool/protected_build.py <work folder> <Overture release, e.g. 2026-11-19.0> <out.geojsons>
       python3 tool/protected_build.py --check <current sources.json> <attempt.json>
       python3 tool/protected_build.py --compare <current sources.json> <new sources.json>

Automatic refresh (Gál Timea, 2026-12-03): the newest version of every source is found by the script itself (the
newest Natura 2000 and NatDA folders on the EEA server, the newest PAD-US on ScienceBase, the newest CPCAD and CAPAD,
the newest Overture release). --check compares those "fingerprints" with the ones the current data was built from
and says whether a build is due (the workflow runs it every day). --compare refuses an upload that is worse than the
current data: a source missing that was there, or a count fallen by more than a quarter.

The two EEA files are taken from the work folder when they are there: a .gpkg (or a .zip with one) whose name has
"natura" in it, and one with "natda" (or "cdda"): the workflow puts them there from the GitHub release "protected-sources" when it exists
(for when the EEA data server cannot be reached; see the workflow). Without them the script downloads them from the
EEA server itself. When that fails too (on 2026-12-01..03 the EEA's systems were down), the build goes on with
OpenStreetMap only and writes "eea": false in <out>.json; the backend then uses OpenStreetMap everywhere and says the
check may be incomplete (Gál Timea, 2026-12-03). Run the workflow again once the EEA is back.

Sources
  Natura 2000 (vector), version end 2024, EEA          CC BY 4.0, DG ENV          src 0, all strict
    https://sdi.eea.europa.eu/webdav/datastore/public/eea_v_3035_100_k_natura2000_p_2024_v01_r00/
  Nationally designated areas (NatDA, formerly CDDA),   CC BY 4.0, EEA             src 1, strict unless IUCN V/VI
  public access, July 2026 (version 24), EEA
    https://sdi.eea.europa.eu/webdav/datastore/public/eea_v_4326_100_k_natda-poly_p_2025-2026_v24_r00/
  OpenStreetMap protected areas, as Overture Maps      ODbL, © OpenStreetMap      src 2, strict for national parks,
  base/land_use with subtype "protected"               contributors               nature reserves, wilderness and
                                                                                  natural monuments; others (protected
                                                                                  landscapes, state parks, "protected")
                                                                                  only warn
  Protected Areas Database of the United States       public domain, USGS        src 3, GAP 1-2 strict, GAP 3 only
  (PAD-US) 4.1, U.S. Geological Survey                 (doi 10.5066/P96WBCHS)     warns; GAP 4 and the proclamation
    https://www.sciencebase.gov/catalog/item/652d4fc5d34e44db0e2ee45e               boundaries are left out
  Canadian Protected and Conserved Areas Database     Open Government           src 4, protected areas strict
  (CPCAD), its official map service, Environment and   Licence - Canada          unless IUCN V/VI; OECMs (other
  Climate Change Canada (maps-cartes.ec.gc.ca)                                    conserved areas) only warn;
                                                                                  delisted and marine left out
  Collaborative Australian Protected Areas Database   CC BY 4.0,                 src 5, strict unless IUCN V/VI
  (CAPAD), the newest terrestrial, DCCEEW (data.gov.au) (c) Commonwealth of
                                                        Australia
  Not the WDPA (Protected Planet): its terms do not allow commercial use.

Official national data outside Europe (Gál Timea, 2026-12-03): each country whose data was built is listed in
<out>.json under "national" (e.g. ["US"]); there the backend uses only that country's data. A national source that
cannot be downloaded is left out with a warning, like the EEA.

Each feature: {"n": name, "c": site code ("" for OpenStreetMap), "src": 0/1/2, "s": 2 strict / 1 landscape}.
Needs GDAL (ogr2ogr, ogrinfo) and duckdb (pip). Prints the counts; writes <out>.json with them.
"""
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.parse
import zipfile

NATURA = "https://sdi.eea.europa.eu/webdav/datastore/public/eea_v_3035_100_k_natura2000_p_2024_v01_r00/"
NATDA = "https://sdi.eea.europa.eu/webdav/datastore/public/eea_v_4326_100_k_natda-poly_p_2025-2026_v24_r00/"
PADUS_ITEM = "652d4fc5d34e44db0e2ee45e"  # ScienceBase item of PAD-US 4.1, when the search fails
EEA_ROOT = "https://sdi.eea.europa.eu/webdav/datastore/public/"
NATURA_RE = r"eea_v_3035_100_k_natura2000_p_(\d{4})_v(\d+)_r(\d+)$"
NATDA_RE = r"eea_v_4326_100_k_natda-poly_p_(\d{4})-(\d{4})_v(\d+)_r(\d+)$"
PADUS_SEARCH = ("https://www.sciencebase.gov/catalog/items?q=%22Protected+Areas+Database+of+the+United+States%22"
                "&format=json&max=100&fields=title")
OVERTURE_LIST = "https://overturemaps-us-west-2.s3.amazonaws.com/?list-type=2&prefix=release/&delimiter=/"
# The official CPCAD map service of Environment and Climate Change Canada (same data and licence as the file
# geodatabase, whose download page lists its files only through JavaScript, 2026-12-03).
CPCAD_LAYER = "https://maps-cartes.ec.gc.ca/arcgis/rest/services/CWS_SCF/CPCAD/MapServer/0"
CPCAD_WHERE = "BIOME='T' AND STATUS<>0"
CAPAD_SEARCH = "https://data.gov.au/data/api/3/action/package_search?q=%22CAPAD%22%20Terrestrial&rows=100"
CAPAD_ITEM = "ec356a872d8048459fe78fc80213dc70"  # CAPAD 2024 Terrestrial on fed.dcceew.gov.au, when the search fails
CAPAD_DOWNLOAD = "https://fed.dcceew.gov.au/api/download/v1/items/{}/geojson?layers=0"
SCIENCEBASE = "https://www.sciencebase.gov/catalog/"

OSM_STRICT = {"national_park", "nature_reserve", "strict_nature_reserve", "wilderness_area", "natural_monument",
              "species_management_area"}


CURL = ["curl", "-4", "-sSfL", "--retry", "6", "--retry-delay", "30", "--retry-all-errors",
        "--connect-timeout", "60", "--max-time", "600"]


def listing(url):
    """The links of a WebDAV folder page (Apache index), only those inside the folder.
    Over IPv4 with retries: the EEA server did not answer the GitHub runner at the first try (2026-12-01)."""
    html = subprocess.run(CURL + [url], capture_output=True, text=True, check=True).stdout
    out = set()
    for href in re.findall(r'href="([^"?#]+)"', html):
        full = urllib.parse.urljoin(url, href)
        if full.startswith(url) and full != url:
            out.add(full)
    return sorted(out)


def find(url, want, depth=3):
    """The first file under the folder whose name matches the regex (searching sub-folders)."""
    links = listing(url)
    for link in links:
        if not link.endswith("/") and re.search(want, link.rsplit("/", 1)[1], re.I):
            return link
    if depth > 0:
        for link in links:
            if link.endswith("/"):
                hit = find(link, want, depth - 1)
                if hit:
                    return hit
    return None


def download(url, folder):
    return unzipped(fetch(url, folder), folder)


def fetch(url, folder, name=None):
    """Downloads the file into the folder (once) and returns its path."""
    os.makedirs(folder, exist_ok=True)
    path = os.path.join(folder, name or url.rsplit("/", 1)[1])
    if not os.path.exists(path):
        t = time.time()
        subprocess.run(["aria2c", "-x", "8", "-s", "8", "--max-tries=10", "--retry-wait=30", "--connect-timeout=60",
                        "--disable-ipv6=true", "--summary-interval=60",
                        "-d", folder, "-o", os.path.basename(path), url], check=True)
        print(f"downloaded {url} ({os.path.getsize(path) / 1e6:.0f} MB) in {time.time() - t:.0f}s", flush=True)
    return path


def unzipped(path, folder):
    """The GeoPackage itself: the file, or the first .gpkg inside the zip."""
    if path.lower().endswith(".zip"):
        with zipfile.ZipFile(path) as z:
            names = [n for n in z.namelist() if n.lower().endswith(".gpkg")]
            if not names:
                sys.exit(f"No .gpkg in {path}: {z.namelist()[:20]}")
            z.extract(names[0], folder)
            return os.path.join(folder, names[0])
    return path


def local(folder, *words):
    """A .gpkg or .zip in the folder whose name has one of the words, or None."""
    if not os.path.isdir(folder):
        return None
    for f in sorted(os.listdir(folder)):
        low = f.lower()
        if low.endswith((".gpkg", ".zip")) and any(w in low for w in words):
            return os.path.join(folder, f)
    return None


def polygon_layer(gpkg, prefer=None):
    """The layer with polygons and the most features (or the one whose name matches prefer)."""
    info = subprocess.run(["ogrinfo", "-ro", "-so", "-al", gpkg], capture_output=True, text=True, check=True).stdout
    best, most = None, -1
    for block in info.split("\nLayer name: ")[1:]:
        name = block.split("\n", 1)[0].strip()
        geom = re.search(r"Geometry: (.+)", block)
        count = re.search(r"Feature Count: (\d+)", block)
        if not geom or not re.search("Polygon|Surface|Unknown", geom.group(1)) or not count:
            continue
        if prefer and re.search(prefer, name, re.I):
            return name
        if int(count.group(1)) > most:
            best, most = name, int(count.group(1))
    if best is None:
        raise LookupError(f"No polygon layer in {gpkg}:\n{info[:3000]}")
    print(f"{gpkg}: layer {best} ({most} features)", flush=True)
    return best


def pick(props, *names):
    low = {k.lower(): v for k, v in props.items()}
    for n in names:
        v = low.get(n.lower())
        if v not in (None, ""):
            return str(v).strip()
    return ""


def eea(gpkg, src, out, prefer=None):
    """Writes the EEA areas (reprojected to WGS 84) with name, code and strength; returns their count."""
    layer = polygon_layer(gpkg, prefer)
    tmp = gpkg + ".geojsons"
    subprocess.run(["ogr2ogr", "-f", "GeoJSONSeq", "-t_srs", "EPSG:4326", "-lco", "RS=NO", tmp, gpkg, layer],
                   check=True)
    n = 0
    strong = weak = 0
    with open(tmp) as f:
        for line in f:
            line = line.strip().lstrip("\x1e")
            if not line:
                continue
            feat = json.loads(line)
            if not feat.get("geometry"):
                continue
            p = feat.get("properties") or {}
            if n == 0:
                print(f"  fields: {sorted(p)}", flush=True)
            name = pick(p, "SITENAME", "siteName", "site_name", "name", "NAME")
            code = pick(p, "SITECODE", "siteCode", "cddaId", "CDDA_ID", "siteId", "localId", "inspireId")
            s = 2
            if src == 1:
                iucn = pick(p, "iucnCategory", "IUCNCAT", "iucn_category", "iucnCat").upper()
                if iucn in ("V", "VI"):
                    s = 1
            if s == 2:
                strong += 1
            else:
                weak += 1
            out.write(json.dumps({"type": "Feature", "geometry": feat["geometry"],
                                  "properties": {"n": name, "c": code, "src": src, "s": s}},
                                 ensure_ascii=False, separators=(",", ":")) + "\n")
            n += 1
    os.remove(tmp)
    print(f"  {n} areas ({strong} strict, {weak} landscape)", flush=True)
    return n


def sciencebase_file(item, want, avoid, depth=2):
    """(name, [urls]) of the first file of the ScienceBase item, or of its child items, whose name matches want and
    not avoid; None when there is none. The direct file link ("url", catalog/file/get) comes first: the
    "downloadUri" (manager/download) gave a small page instead of the zip on 2026-12-03."""
    j = json.loads(subprocess.run(CURL + [f"{SCIENCEBASE}item/{item}?format=json"], capture_output=True, text=True,
                                  check=True).stdout)
    for f in j.get("files", []):
        name = f.get("name", "")
        if re.search(want, name, re.I) and not re.search(avoid, name, re.I):
            # The classic file link first: the new "manager" links answer with a JavaScript page (2026-12-03).
            classic = f"{SCIENCEBASE}file/get/{item}?name={urllib.parse.quote(name)}"
            return name, [u for u in (classic, f.get("url"), f.get("downloadUri")) if u]
    if depth > 0:
        kids = json.loads(subprocess.run(CURL + [f"{SCIENCEBASE}items?parentId={item}&format=json&max=100"],
                                         capture_output=True, text=True, check=True).stdout)
        for kid in kids.get("items", []):
            hit = sciencebase_file(kid["id"], want, avoid, depth - 1)
            if hit:
                return hit
    return None


def padus(work, out):
    """Writes the PAD-US areas (USA): GAP status 1-2 strict, 3 a warning only; 4 (no protection) and the
    proclamation boundaries (outer lines of national forests and the like, with private land inside) left out.
    Returns the count, or None when PAD-US cannot be had."""
    try:
        item, version = FOUND.get("US") or newest_padus()
        hit = sciencebase_file(item, r"PADUS.*Geodatabase.*\.zip$", r"state|region|doi|_raster")
        if not hit:
            raise LookupError("PAD-US national geodatabase not found on ScienceBase")
        name, urls = hit
        print(f"PAD-US: {name}", flush=True)
        path = fetch_zip(urls, os.path.join(work, "padus"), name)
        folder = os.path.join(work, "padus", "gdb")
        with zipfile.ZipFile(path) as z:
            z.extractall(folder)
        gdbs = [os.path.join(r, d) for r, ds, _ in os.walk(folder) for d in ds if d.lower().endswith(".gdb")]
        if not gdbs:
            raise LookupError(f"No .gdb in {name}")
        n = national_layer(gdbs[0], r"combined", 3, f"PAD-US {version}", padus_kind, out)
        LABELS["US"] = (f"Protected Areas Database of the United States (PAD-US) {version}, "
                        "U.S. Geological Survey (public domain)")
        shutil.rmtree(folder)  # room on the runner's disk
        os.remove(path)
        return n
    except NATIONAL_ERRORS as e:
        print(f"WITHOUT PAD-US: {e}. The USA falls back to OpenStreetMap.", flush=True)
        return None


def fetch_zip(urls, folder, name):
    """Downloads the first of the links that gives a real zip; the others are tried when one gives a page."""
    path = os.path.join(folder, name)
    for url in urls:
        if os.path.exists(path):
            os.remove(path)
        try:
            fetch(url, folder, name)
        except subprocess.CalledProcessError as e:
            print(f"  {url}: {e}", flush=True)
            continue
        if zipfile.is_zipfile(path):
            return path
        with open(path, "rb") as f:
            head = f.read(300)
        print(f"  {url} gave {os.path.getsize(path)} bytes, not a zip: {head!r}", flush=True)
    raise LookupError(f"none of the links gave the zip {name}: {urls}")


def padus_kind(p):
    """GAP 1-2 strict, GAP 3 a warning; GAP 4 and the proclamation boundaries left out."""
    gap = pick(p, "GAP_Sts", "GAP_Status", "gap_sts")[:1]
    if gap not in ("1", "2", "3") or pick(p, "Category", "FeatClass").lower() == "proclamation":
        return None
    return pick(p, "Unit_Nm", "Loc_Nm", "Des_Nm"), 2 if gap in ("1", "2") else 1


NATIONAL_ERRORS = (subprocess.CalledProcessError, LookupError, zipfile.BadZipFile, KeyError, ValueError, OSError)


def national_layer(path, prefer, src, label, kind, out):
    """Writes one national source's areas: kind(properties) gives (name, strength 2/1) or None to leave it out.
    Returns the count."""
    layer = polygon_layer(path, prefer)
    tmp = path.rstrip("/\\") + ".geojsons"
    subprocess.run(["ogr2ogr", "-f", "GeoJSONSeq", "-t_srs", "EPSG:4326", "-nlt", "MULTIPOLYGON",
                    "-lco", "RS=NO", tmp, path, layer], check=True)
    n = strong = skipped = 0
    with open(tmp) as f:
        for line in f:
            line = line.strip().lstrip("\x1e")
            if not line:
                continue
            feat = json.loads(line)
            if not feat.get("geometry"):
                continue
            p = feat.get("properties") or {}
            if n + skipped == 0:
                print(f"  {label} fields: {sorted(p)}", flush=True)
            k = kind(p)
            if k is None:
                skipped += 1
                continue
            name, s = k
            strong += s == 2
            out.write(json.dumps({"type": "Feature", "geometry": feat["geometry"],
                                  "properties": {"n": name, "c": "", "src": src, "s": s}},
                                 ensure_ascii=False, separators=(",", ":")) + "\n")
            n += 1
    os.remove(tmp)
    print(f"  {label}: {n} areas ({strong} strict, {n - strong} warning only), {skipped} left out", flush=True)
    return n


def curl_json(url):
    return json.loads(subprocess.run(CURL + [url], capture_output=True, text=True, check=True).stdout)


def iucn_weak(v):
    """IUCN V or VI (also as the CPCAD codes 6 and 7)."""
    v = str(v).strip().upper()
    return v in ("V", "VI", "6", "7")


def cpcad_kind(p):
    """Protected areas strict unless IUCN V/VI; OECMs only warn; delisted, marine and 'not applicable' left out."""
    if pick(p, "STATUS") == "0" or pick(p, "BIOME").upper() == "M":
        return None
    df = pick(p, "PA_OECM_DF")
    if df in ("5", ""):
        return None
    oecm = df in ("2", "4")
    return pick(p, "NAME_E", "NAME_F", "NAME_IND"), 1 if oecm or iucn_weak(pick(p, "IUCN_CAT")) else 2


def cpcad_version():
    """The CPCAD map service's last edit (or its count and largest id): changes when a new CPCAD is published."""
    info = curl_json(CPCAD_LAYER + "?f=json")
    edited = (info.get("editingInfo") or {}).get("lastEditDate")
    if edited:
        return time.strftime("%Y-%m-%d", time.gmtime(edited / 1000))
    ids = cpcad_ids()
    return f"{len(ids)} areas, largest id {max(ids)}"


def cpcad_ids():
    q = urllib.parse.urlencode({"where": CPCAD_WHERE, "returnIdsOnly": "true", "f": "json"})
    ids = curl_json(f"{CPCAD_LAYER}/query?{q}").get("objectIds") or []
    if not ids:
        raise LookupError("the CPCAD map service gave no areas")
    return sorted(ids)


def cpcad(work, out):
    """Writes the CPCAD areas (Canada, on land, not delisted) from the official map service, 200 at a time;
    the count, or None when they cannot be had."""
    try:
        version = FOUND.get("CA") or cpcad_version()
        ids = cpcad_ids()
        folder = os.path.join(work, "cpcad")
        os.makedirs(folder, exist_ok=True)
        path = os.path.join(folder, "cpcad.geojsons")
        t = time.time()
        with open(path, "w") as f:
            for i in range(0, len(ids), 200):
                q = urllib.parse.urlencode({
                    "objectIds": ",".join(map(str, ids[i:i + 200])),
                    "outFields": "NAME_E,NAME_F,NAME_IND,PA_OECM_DF,IUCN_CAT,STATUS,BIOME",
                    "outSR": "4326", "geometryPrecision": "6", "f": "geojson"})
                page = curl_json(f"{CPCAD_LAYER}/query?{q}")
                for feat in page.get("features", []):
                    f.write(json.dumps(feat, ensure_ascii=False, separators=(",", ":")) + "\n")
        print(f"CPCAD: {len(ids)} areas from the map service in {time.time() - t:.0f}s", flush=True)
        n = national_layer(path, None, 4, "CPCAD", cpcad_kind, out)
        edition = f", {version}" if re.fullmatch(r"\d{4}-\d{2}-\d{2}", version) else ""
        LABELS["CA"] = (f"Canadian Protected and Conserved Areas Database (CPCAD{edition}), Environment and "
                        "Climate Change Canada. Contains information licensed under the Open Government Licence – "
                        "Canada")
        return n
    except NATIONAL_ERRORS as e:
        print(f"WITHOUT CPCAD: {e}. Canada falls back to OpenStreetMap.", flush=True)
        return None


def capad_item(strict=False):
    """The newest current CAPAD terrestrial item on fed.dcceew.gov.au (from data.gov.au), or the 2024 one (strict:
    an error instead)."""
    try:
        best = None
        results = curl_json(CAPAD_SEARCH)["result"]["results"]
        for pkg in results:
            # "Collaborative Australian Protected Areas Database (CAPAD) 2024 - Terrestrial" (any dash, any spacing)
            m = re.search(r"CAPAD\W*(20\d\d)\W.*terrestrial", pkg.get("title", ""), re.I)
            if not m or "not current" in pkg["title"].lower():
                continue
            for r in pkg.get("resources", []):
                item = re.search(r"/items/([0-9a-f]{32})", r.get("url", ""))
                if item and (best is None or int(m.group(1)) > best[0]):
                    best = (int(m.group(1)), item.group(1))
        if best:
            print(f"CAPAD: {best[0]} terrestrial ({best[1]})", flush=True)
            CAPAD_YEAR[best[1]] = best[0]
            return best[1]
        print(f"CAPAD search: no current terrestrial release among {[p.get('title') for p in results][:30]}",
              flush=True)
    except NATIONAL_ERRORS + (json.JSONDecodeError,) as e:
        if strict:
            raise
        print(f"CAPAD search on data.gov.au failed ({e}); using the 2024 release", flush=True)
    if strict:
        raise LookupError("no current CAPAD terrestrial found by the search")
    return CAPAD_ITEM


def capad_kind(p):
    """Strict unless IUCN V/VI."""
    return pick(p, "NAME", "PA_NAME"), 1 if iucn_weak(pick(p, "IUCN", "IUCN_CAT")) else 2


def capad(work, out):
    """Writes the CAPAD terrestrial areas (Australia); the count, or None when it cannot be had."""
    try:
        item = FOUND.get("AU") or capad_item()
        path = fetch(CAPAD_DOWNLOAD.format(item), os.path.join(work, "capad"), "capad.geojson")
        n = national_layer(path, None, 5, "CAPAD", capad_kind, out)
        LABELS["AU"] = (f"Collaborative Australian Protected Areas Database (CAPAD) {CAPAD_YEAR.get(item, '')}".strip()
                        + ", © Commonwealth of Australia (DCCEEW), CC BY 4.0")
        os.remove(path)
        return n
    except NATIONAL_ERRORS as e:
        print(f"WITHOUT CAPAD: {e}. Australia falls back to OpenStreetMap.", flush=True)
        return None


def overture(release, out):
    """Writes the OpenStreetMap protected areas from Overture's base/land_use; returns the counts by class."""
    import duckdb
    con = duckdb.connect()
    for sql in ("INSTALL httpfs", "LOAD httpfs", "INSTALL spatial", "LOAD spatial", "SET s3_region='us-west-2'"):
        con.execute(sql)
    src = f"read_parquet('s3://overturemaps-us-west-2/release/{release}/theme=base/type=land_use/*', hive_partitioning=1)"
    gtype = con.execute(f"SELECT typeof(geometry) FROM {src} LIMIT 1").fetchone()[0]
    geom = "geometry" if gtype.upper().startswith("GEOMETRY") else "ST_GeomFromWKB(geometry)"
    t = time.time()
    rows = con.execute(f"""
        SELECT names.primary, class, ST_AsGeoJSON({geom})
        FROM {src}
        WHERE subtype = 'protected' AND ST_GeometryType({geom}) IN ('POLYGON', 'MULTIPOLYGON')""")
    counts = {}
    while True:
        batch = rows.fetchmany(20000)
        if not batch:
            break
        for name, cls, geojson in batch:
            s = 2 if cls in OSM_STRICT else 1
            counts[cls] = counts.get(cls, 0) + 1
            out.write('{"type":"Feature","geometry":' + geojson + ',"properties":'
                      + json.dumps({"n": name or "", "c": "", "src": 2, "s": s}, ensure_ascii=False,
                                   separators=(",", ":")) + "}\n")
    print(f"Overture {release}: {sum(counts.values())} protected areas in {time.time() - t:.0f}s: {counts}", flush=True)
    return counts


def eea_files(work):
    """The two EEA GeoPackages with where they came from, from the work folder or the EEA server;
    None when the EEA server cannot be reached or does not have them."""
    natura = local(work, "natura")
    natda = local(work, "natda", "cdda")
    natura_from = natura and os.path.basename(natura)
    natda_from = natda and os.path.basename(natda)
    if not natura or not natda:
        print("EEA files not all in the work folder, trying the EEA server", flush=True)
    try:
        natura_dir, natda_dir = FOUND.get("EEA") or newest_eea()
        if not natura:
            natura_from = find(natura_dir, r"\.gpkg(\.zip)?$|gpkg.*\.zip$")
            if not natura_from:
                raise LookupError("Natura 2000 GeoPackage not found on the EEA server")
            natura = download(natura_from, work)
        if not natda:
            natda_from = (find(natda_dir, r"Europe.*\.gpkg(\.zip)?$|Europe.*gpkg.*\.zip$")
                          or find(natda_dir, r"\.gpkg(\.zip)?$|\.zip$"))
            if not natda_from:
                raise LookupError("NatDA GeoPackage not found on the EEA server")
            natda = download(natda_from, work)
    except (subprocess.CalledProcessError, LookupError) as e:
        print(f"WITHOUT THE EEA DATA: {e}. Building with OpenStreetMap only; run again once the EEA is back.",
              flush=True)
        return None
    print(f"Natura 2000: {natura_from}\nNatDA: {natda_from}", flush=True)
    LABELS["EEA"] = eea_label(natura_dir, natda_dir)
    return natura, natura_from, natda, natda_from


# --- newest versions, fingerprints, the daily check and the comparison (Gál Timea, 2026-12-03) ---

FOUND = {}       # what fingerprints() found, so the build uses the same versions
LABELS = {}      # the source line of each part that was built, for the report
CAPAD_YEAR = {CAPAD_ITEM: 2024}


def newest_eea():
    """The newest Natura 2000 and NatDA folders on the EEA server; the known ones when it lists none."""
    links = [l.rstrip("/") for l in listing(EEA_ROOT)]

    def best(rx, fallback):
        hits = [(tuple(int(g) for g in m.groups()), l) for l in links for m in [re.search(rx, l)] if m]
        return max(hits)[1] + "/" if hits else fallback
    return best(NATURA_RE, NATURA), best(NATDA_RE, NATDA)


def eea_label(natura_dir, natda_dir):
    n = re.search(NATURA_RE, natura_dir.rstrip("/"))
    d = re.search(NATDA_RE, natda_dir.rstrip("/"))
    natura = f"Natura 2000 (end {n.group(1)})" if n else "Natura 2000"
    natda = (f"Nationally designated areas ({d.group(1)}-{d.group(2)}, version {int(d.group(3))})" if d
             else "Nationally designated areas")
    return f"{natura} and {natda}, European Environment Agency (CC BY 4.0)"


def newest_padus(strict=False):
    """(ScienceBase item, version) of the newest PAD-US; the 4.1 item when the search finds none (strict: an error,
    so the daily check does not take an older fallback for a new version)."""
    try:
        best = None
        for it in curl_json(PADUS_SEARCH).get("items", []):
            m = re.fullmatch(r"Protected Areas Database of the United States \(PAD-US\) (\d+)(?:\.(\d+))?",
                             it.get("title", "").strip())
            if m:
                v = (int(m.group(1)), int(m.group(2) or 0))
                if best is None or v > best[0]:
                    best = (v, it["id"])
        if best:
            return best[1], f"{best[0][0]}.{best[0][1]}"
    except NATIONAL_ERRORS as e:
        if strict:
            raise
        print(f"PAD-US search failed ({e}); using 4.1", flush=True)
    if strict:
        raise LookupError("no PAD-US found by the search")
    return PADUS_ITEM, "4.1"


def newest_overture():
    xml = subprocess.run(CURL + [OVERTURE_LIST], capture_output=True, text=True, check=True).stdout
    releases = re.findall(r"<Prefix>release/([^/<]+)/</Prefix>", xml)
    if not releases:
        raise LookupError("no Overture releases listed")
    return max(releases, key=lambda r: [int(x) for x in re.findall(r"\d+", r)])


def fingerprints():
    """The newest version of every source, as short strings (None where it could not be checked)."""
    out = {}
    checks = {
        "overture": newest_overture,
        "eea": lambda: FOUND.setdefault("EEA", newest_eea()),
        "padus": lambda: FOUND.setdefault("US", newest_padus(strict=True)),
        "cpcad": lambda: FOUND.setdefault("CA", cpcad_version()),
        "capad": lambda: FOUND.setdefault("AU", capad_item(strict=True)),
    }
    for key, check in checks.items():
        try:
            v = check()
            out[key] = " · ".join(x.rstrip("/").rsplit("/", 1)[-1] for x in v) if isinstance(v, tuple) else str(v)
        except Exception as e:  # noqa: BLE001 - a site being down is not a new version
            print(f"::warning::{key}: could not check ({e})", flush=True)
            out[key] = None
    return out


def check(current_path, attempt_path):
    """Prints whether a build is due and writes new=true/false to $GITHUB_OUTPUT. Due when a source has a version
    the current data was not built from, unless the same versions were already tried in the last 7 days."""
    global CURL  # a quick look: a site that does not answer within a minute counts as "could not check"
    CURL = ["curl", "-4", "-sSfL", "--retry", "1", "--connect-timeout", "20", "--max-time", "60"]
    current = json.load(open(current_path)) if os.path.exists(current_path) else {}
    built = current.get("fingerprints")
    now = fingerprints()
    if built is None:
        changed = ["(the current data has no fingerprints yet)"]
    else:
        changed = [k for k, v in now.items() if v is not None and v != built.get(k)]
    attempt = json.load(open(attempt_path)) if os.path.exists(attempt_path) else {}
    recent = attempt.get("fingerprints") == now and time.time() - attempt.get("at", 0) < 7 * 86400
    due = bool(changed) and not recent
    lines = ["### Protected areas: newest versions", "", "| Source | Built from | Newest |", "|---|---|---|"]
    lines += [f"| {k} | {(built or {}).get(k) or '-'} | {v or 'could not check'}"
              f"{' ← new' if k in changed else ''} |" for k, v in now.items()]
    lines += ["", f"Build: **{'yes' if due else 'no'}**"
              + (" (these versions were already tried in the last 7 days)" if changed and recent else "")]
    report = "\n".join(lines)
    print(report)
    for var, text in (("GITHUB_STEP_SUMMARY", report + "\n"), ("GITHUB_OUTPUT", f"new={'true' if due else 'false'}\n")):
        if os.environ.get(var):
            with open(os.environ[var], "a") as f:
                f.write(text)
    if due:
        with open(attempt_path, "w") as f:
            json.dump({"fingerprints": now, "at": int(time.time())}, f, indent=1)
    return 0


COUNTED = ("natura2000", "natda", "padus", "cpcad", "capad")


def compare(current_path, new_path):
    """Exit 1 (no upload) when the new build is worse than the current data."""
    if not os.path.exists(current_path):
        print("No current data: the new build goes up.")
        return 0
    old, new = json.load(open(current_path)), json.load(open(new_path))
    problems = []
    if old.get("eea") and not new.get("eea"):
        problems.append("the EEA data was in the current build but is missing now")
    for c in old.get("national", []):
        if c not in new.get("national", []):
            problems.append(f"the official data of {c} was in the current build but is missing now")
    totals = {k: old.get(k) for k in COUNTED} | {"openstreetmap": sum((old.get("openstreetmap") or {}).values())}
    news = {k: new.get(k) for k in COUNTED} | {"openstreetmap": sum((new.get("openstreetmap") or {}).values())}
    for k, before in totals.items():
        after = news.get(k)
        if before and after and after < 0.75 * before:
            problems.append(f"{k}: {after} areas, {before} before (fell by more than a quarter)")
    for p in problems:
        print(f"::error::{p}")
    if problems:
        print("Not uploaded: the current data stays. If the change is real, run the workflow by hand with 'force'.")
        return 1
    print("The new build is not worse than the current data: it goes up.")
    return 0


def main(work, release, out_path):
    prints = fingerprints()
    prints["overture"] = release
    files = eea_files(work)
    counts = {"eea": files is not None, "national": []}
    with open(out_path, "w") as out:
        if files:
            natura, natura_from, natda, natda_from = files
            counts["natura2000"] = eea(unzipped(natura, work), 0, out)
            counts["natda"] = eea(unzipped(natda, work), 1, out)
            counts.update({"natura2000From": natura_from, "natdaFrom": natda_from})
        for country, key, build in (("US", "padus", padus), ("CA", "cpcad", cpcad), ("AU", "capad", capad)):
            try:
                n = build(work, out)
            except Exception as e:  # noqa: BLE001 - one country's data must not stop the whole build
                print(f"::warning::WITHOUT {key.upper()}: {e!r}. That country falls back to OpenStreetMap.", flush=True)
                n = None
            if n:
                counts["national"].append(country)
                counts[key] = n
        counts["openstreetmap"] = overture(release, out)
    built = {"eea": counts["eea"], "padus": "US" in counts["national"], "cpcad": "CA" in counts["national"],
             "capad": "AU" in counts["national"], "overture": True}
    counts.update({"overture": release, "built": time.strftime("%Y-%m-%d"), "labels": LABELS,
                   "fingerprints": {k: (v if built[k] else None) for k, v in prints.items()}})
    with open(out_path + ".json", "w") as f:
        json.dump(counts, f, indent=1, ensure_ascii=False)
    print(json.dumps(counts, indent=1))


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    if sys.argv[1] == "--check":
        sys.exit(check(sys.argv[2], sys.argv[3]))
    if sys.argv[1] == "--compare":
        sys.exit(compare(sys.argv[2], sys.argv[3]))
    main(*sys.argv[1:])
