"""Builds the climate table the backend uses to turn a few months of bills into a year: the average
2 m air temperature of each calendar month, 2016-2025, on a 0.25° grid over the whole world.

Usage: python3 tool/climate_build.py <ERA5 monthly means .nc> <out folder>

Source
  ERA5 monthly averaged reanalysis on single levels, 2 m temperature ("2m_temperature",
  product "monthly_averaged_reanalysis"), Copernicus Climate Change Service (C3S) Climate Data Store,
  0.25° x 0.25°, licence CC-BY 4.0. Hersbach et al. (2023): ERA5 monthly averaged data on single
  levels from 1940 to present. DOI 10.24381/cds.f17050d7.
  Years 2016-2025: the last ten full years, closer to today's winters than a 30-year normal
  (decided with Gál Timea, 2026-11-21).

Writes to <out>:
  t2m-monthly.bin.gz  gzip of:
                        8 bytes  b"WSCLIM1\\0"
                        int32    rows (721), int32 columns (1440)       big-endian
                        float32  latitude of row 0 (90.0), longitude of column 0 (0.0), step (0.25)
                        int16    12 x rows x columns, month-major (January first, then row, then
                                 column): tenths of a degree Celsius; -32768 = no data
  t2m-monthly.json    the source, years, sizes, and a check value for Cluj-Napoca
The backend reads it with the same layout (ClimateData.java). Heating and cooling degree days are
worked out from these temperatures there, so the formula can change without a new download.
"""
import gzip
import json
import os
import struct
import sys
from datetime import datetime, timezone

import numpy as np
from netCDF4 import Dataset, num2date

# The 10 years averaged: up to CLIMATE_LAST_YEAR (the workflow sets it to the newest complete year; Gál Timea,
# 2026-12-03), 2016-2025 without it.
LAST_YEAR = int(os.environ.get("CLIMATE_LAST_YEAR") or 2025)
YEARS = range(LAST_YEAR - 9, LAST_YEAR + 1)
MAGIC = b"WSCLIM1\0"
NO_DATA = -32768


def main(src, out):
    ds = Dataset(src)
    var = ds.variables["t2m"]
    time_name = "valid_time" if "valid_time" in ds.variables else "time"
    tv = ds.variables[time_name]
    times = num2date(tv[:], tv.units, only_use_cftime_datetimes=False)
    lat = ds.variables["latitude"][:]
    lon = ds.variables["longitude"][:]
    rows, cols = len(lat), len(lon)
    step = float(abs(lat[1] - lat[0]))
    assert abs(lat[0] - 90) < 1e-6 and abs(lon[0]) < 1e-6 and abs(step - 0.25) < 1e-6, (lat[0], lon[0], step)

    sums = np.zeros((12, rows, cols), dtype=np.float64)
    counts = np.zeros((12, rows, cols), dtype=np.int32)
    seen = {m: set() for m in range(12)}
    for i, t in enumerate(times):
        if t.year not in YEARS:
            continue
        m = t.month - 1
        field = var[i]
        if field.ndim == 3:  # an extra expver dimension in near-real-time data
            field = np.ma.max(field, axis=0)
        k = np.ma.getdata(field).astype(np.float64) - 273.15
        ok = ~np.ma.getmaskarray(field) & np.isfinite(k)
        sums[m][ok] += k[ok]
        counts[m][ok] += 1
        seen[m].add(t.year)
    for m in range(12):
        missing = set(YEARS) - seen[m]
        assert not missing, f"month {m + 1} is missing years {sorted(missing)}"

    with np.errstate(invalid="ignore", divide="ignore"):
        mean = sums / counts
    write_outputs(mean, counts > 0, step, out,
                  "ERA5 monthly averaged reanalysis, 2m_temperature, C3S Climate Data Store (CC-BY 4.0), DOI 10.24381/cds.f17050d7")


def write_outputs(mean, ok, step, out, source):
    """Writes t2m-monthly.bin.gz and .json from the 12 monthly means (°C, rows from 90° N, columns from 0° E).
    Also used by tool/climate_build_ncar.py, which builds the same file from the NCAR copy of ERA5."""
    rows, cols = mean.shape[1], mean.shape[2]
    tenths = np.where(ok, np.round(np.nan_to_num(mean) * 10), NO_DATA).astype(">i2")

    header = MAGIC + struct.pack(">ii", rows, cols) + struct.pack(">fff", 90.0, 0.0, step)
    path = f"{out}/t2m-monthly.bin.gz"
    with gzip.open(path, "wb", compresslevel=9) as f:
        f.write(header)
        f.write(tenths.tobytes())

    # Cluj-Napoca, as a check that rows and columns are the right way round.
    r, c = round((90 - 46.77) / step), round(23.59 / step) % cols
    cluj = [int(tenths[m, r, c]) / 10 for m in range(12)]
    info = {
        "source": source,
        "years": [YEARS.start, YEARS.stop - 1],
        "rows": rows,
        "columns": cols,
        "step": step,
        "built": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%MZ"),
        "checkClujNapocaC": cluj,
    }
    with open(f"{out}/t2m-monthly.json", "w") as f:
        json.dump(info, f, indent=2)
    print(json.dumps(info, indent=2))
    # A cold January and a warm July in Cluj, or the grid is upside down.
    assert cluj[0] < 2 and cluj[6] > 17, cluj


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
