"""Builds the protected areas for the report (Gál Timea, 2026-12-01): one newline-delimited GeoJSON of every protected
area polygon, with what the backend needs (ProtectedData.java), for tippecanoe.

Usage: python3 tool/protected_build.py <work folder> <Overture release, e.g. 2026-11-19.0> <out.geojsons>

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
  (CPCAD), the newest, Environment and Climate          Licence - Canada          unless IUCN V/VI; OECMs (other
  Change Canada (open.canada.ca 6c343726-...)                                     conserved areas) only warn;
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
PADUS_ITEM = "652d4fc5d34e44db0e2ee45e"  # ScienceBase item of PAD-US 4.1
CPCAD_PACKAGE = "https://open.canada.ca/data/api/action/package_show?id=6c343726-1e92-451a-876a-76e17d398a1c"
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
        if not geom or not re.search("Polygon|Surface", geom.group(1)) or not count:
            continue
        if prefer and re.search(prefer, name, re.I):
            return name
        if int(count.group(1)) > most:
            best, most = name, int(count.group(1))
    if best is None:
        sys.exit(f"No polygon layer in {gpkg}:\n{info[:3000]}")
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
            return name, [u for u in (f.get("url"), f.get("downloadUri")) if u]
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
        hit = sciencebase_file(PADUS_ITEM, r"PADUS.*Geodatabase.*\.zip$", r"state|region|doi|_raster")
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
        n = national_layer(gdbs[0], r"combined", 3, "PAD-US", padus_kind, out)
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


def cpcad(work, out):
    """Writes the CPCAD areas (Canada), the newest file geodatabase; the count, or None when it cannot be had."""
    try:
        resources = curl_json(CPCAD_PACKAGE)["result"]["resources"]
        urls = [r["url"] for r in resources if re.search(r"gdb", r.get("format", "") + r.get("url", ""), re.I)]
        if not urls:
            raise LookupError("no file geodatabase in the CPCAD package")
        zips = [u for u in urls if u.lower().split("?")[0].endswith(".zip")]
        if not zips:  # a folder page: the newest .zip in it
            html = subprocess.run(CURL + [urls[0]], capture_output=True, text=True, check=True).stdout
            found = sorted({urllib.parse.urljoin(urls[0], h) for h in re.findall(r'href="([^"]+\.zip[^"]*)"', html, re.I)})
            print(f"CPCAD files: {found}", flush=True)
            zips = found[-1:]
        if not zips:
            raise LookupError(f"no .zip at {urls[0]}")
        url = zips[-1]
        name = urllib.parse.unquote(url.split("?")[0].rsplit("/", 1)[1]) or "cpcad.zip"
        print(f"CPCAD: {url}", flush=True)
        path = fetch_zip([url], os.path.join(work, "cpcad"), name)
        folder = os.path.join(work, "cpcad", "gdb")
        with zipfile.ZipFile(path) as z:
            z.extractall(folder)
        gdbs = [os.path.join(r, d) for r, ds, _ in os.walk(folder) for d in ds if d.lower().endswith(".gdb")]
        if not gdbs:
            raise LookupError(f"No .gdb in {name}")
        n = national_layer(gdbs[0], r"protected|conserved", 4, "CPCAD", cpcad_kind, out)
        shutil.rmtree(folder)
        os.remove(path)
        return n
    except NATIONAL_ERRORS as e:
        print(f"WITHOUT CPCAD: {e}. Canada falls back to OpenStreetMap.", flush=True)
        return None


def capad_item():
    """The newest current CAPAD terrestrial item on fed.dcceew.gov.au (from data.gov.au), or the 2024 one."""
    try:
        best = None
        for pkg in curl_json(CAPAD_SEARCH)["result"]["results"]:
            m = re.search(r"CAPAD\)\s*(\d{4})\s*-\s*Terrestrial", pkg.get("title", ""))
            if not m or "not current" in pkg["title"].lower():
                continue
            for r in pkg.get("resources", []):
                item = re.search(r"/items/([0-9a-f]{32})", r.get("url", ""))
                if item and (best is None or int(m.group(1)) > best[0]):
                    best = (int(m.group(1)), item.group(1))
        if best:
            print(f"CAPAD: {best[0]} terrestrial ({best[1]})", flush=True)
            return best[1]
    except NATIONAL_ERRORS + (json.JSONDecodeError,) as e:
        print(f"CAPAD search on data.gov.au failed ({e}); using the 2024 release", flush=True)
    return CAPAD_ITEM


def capad_kind(p):
    """Strict unless IUCN V/VI."""
    return pick(p, "NAME", "PA_NAME"), 1 if iucn_weak(pick(p, "IUCN", "IUCN_CAT")) else 2


def capad(work, out):
    """Writes the CAPAD terrestrial areas (Australia); the count, or None when it cannot be had."""
    try:
        path = fetch(CAPAD_DOWNLOAD.format(capad_item()), os.path.join(work, "capad"), "capad.geojson")
        n = national_layer(path, None, 5, "CAPAD", capad_kind, out)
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
        if not natura:
            natura_from = find(NATURA, r"\.gpkg(\.zip)?$|gpkg.*\.zip$")
            if not natura_from:
                raise LookupError("Natura 2000 GeoPackage not found on the EEA server")
            natura = download(natura_from, work)
        if not natda:
            natda_from = (find(NATDA, r"Europe.*\.gpkg(\.zip)?$|Europe.*gpkg.*\.zip$")
                          or find(NATDA, r"\.gpkg(\.zip)?$|\.zip$"))
            if not natda_from:
                raise LookupError("NatDA GeoPackage not found on the EEA server")
            natda = download(natda_from, work)
    except (subprocess.CalledProcessError, LookupError) as e:
        print(f"WITHOUT THE EEA DATA: {e}. Building with OpenStreetMap only; run again once the EEA is back.",
              flush=True)
        return None
    print(f"Natura 2000: {natura_from}\nNatDA: {natda_from}", flush=True)
    return natura, natura_from, natda, natda_from


def main(work, release, out_path):
    files = eea_files(work)
    counts = {"eea": files is not None, "national": []}
    with open(out_path, "w") as out:
        if files:
            natura, natura_from, natda, natda_from = files
            counts["natura2000"] = eea(unzipped(natura, work), 0, out)
            counts["natda"] = eea(unzipped(natda, work), 1, out)
            counts.update({"natura2000From": natura_from, "natdaFrom": natda_from})
        for country, key, build in (("US", "padus", padus), ("CA", "cpcad", cpcad), ("AU", "capad", capad)):
            n = build(work, out)
            if n:
                counts["national"].append(country)
                counts[key] = n
        counts["openstreetmap"] = overture(release, out)
    counts.update({"overture": release, "built": time.strftime("%Y-%m-%d")})
    with open(out_path + ".json", "w") as f:
        json.dump(counts, f, indent=1)
    print(json.dumps(counts, indent=1))


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
