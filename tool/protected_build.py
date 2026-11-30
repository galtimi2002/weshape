"""Builds the protected areas for the report (Timi, 2026-12-01): one newline-delimited GeoJSON of every protected
area polygon, with what the backend needs (ProtectedData.java), for tippecanoe.

Usage: python3 tool/protected_build.py <work folder> <Overture release, e.g. 2026-11-19.0> <out.geojsons>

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
  Not the WDPA (Protected Planet): its terms do not allow commercial use.

Each feature: {"n": name, "c": site code ("" for OpenStreetMap), "src": 0/1/2, "s": 2 strict / 1 landscape}.
Needs GDAL (ogr2ogr, ogrinfo) and duckdb (pip). Prints the counts; writes <out>.json with them.
"""
import json
import os
import re
import subprocess
import sys
import time
import urllib.parse
import zipfile

NATURA = "https://sdi.eea.europa.eu/webdav/datastore/public/eea_v_3035_100_k_natura2000_p_2024_v01_r00/"
NATDA = "https://sdi.eea.europa.eu/webdav/datastore/public/eea_v_4326_100_k_natda-poly_p_2025-2026_v24_r00/"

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
    os.makedirs(folder, exist_ok=True)
    path = os.path.join(folder, url.rsplit("/", 1)[1])
    if not os.path.exists(path):
        t = time.time()
        subprocess.run(["aria2c", "-x", "8", "-s", "8", "--max-tries=10", "--retry-wait=30", "--connect-timeout=60",
                        "--disable-ipv6=true", "--summary-interval=60",
                        "-d", folder, "-o", os.path.basename(path), url], check=True)
        print(f"downloaded {url} ({os.path.getsize(path) / 1e6:.0f} MB) in {time.time() - t:.0f}s", flush=True)
    if path.lower().endswith(".zip"):
        with zipfile.ZipFile(path) as z:
            names = [n for n in z.namelist() if n.lower().endswith(".gpkg")]
            if not names:
                sys.exit(f"No .gpkg in {path}: {z.namelist()[:20]}")
            z.extract(names[0], folder)
            os.remove(path)
            return os.path.join(folder, names[0])
    return path


def polygon_layer(gpkg, prefer=None):
    """The layer with polygons and the most features (or the one whose name matches prefer)."""
    info = subprocess.run(["ogrinfo", "-ro", "-so", "-al", gpkg], capture_output=True, text=True, check=True).stdout
    best, most = None, -1
    for block in info.split("\nLayer name: ")[1:]:
        name = block.split("\n", 1)[0].strip()
        geom = re.search(r"Geometry: (.+)", block)
        count = re.search(r"Feature Count: (\d+)", block)
        if not geom or "Polygon" not in geom.group(1) or not count:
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


def main(work, release, out_path):
    natura_url = find(NATURA, r"\.gpkg(\.zip)?$|gpkg.*\.zip$")
    natda_url = find(NATDA, r"Europe.*\.gpkg(\.zip)?$|Europe.*gpkg.*\.zip$") or find(NATDA, r"\.gpkg(\.zip)?$|\.zip$")
    if not natura_url or not natda_url:
        sys.exit(f"EEA files not found: Natura 2000 {natura_url}, NatDA {natda_url}")
    print(f"Natura 2000: {natura_url}\nNatDA: {natda_url}", flush=True)
    counts = {}
    with open(out_path, "w") as out:
        counts["natura2000"] = eea(download(natura_url, work), 0, out)
        counts["natda"] = eea(download(natda_url, work), 1, out)
        counts["openstreetmap"] = overture(release, out)
    counts.update({"overture": release, "natura2000Url": natura_url, "natdaUrl": natda_url,
                   "built": time.strftime("%Y-%m-%d")})
    with open(out_path + ".json", "w") as f:
        json.dump(counts, f, indent=1)
    print(json.dumps(counts, indent=1))


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
