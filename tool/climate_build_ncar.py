"""Builds the same climate table as tool/climate_build.py (t2m-monthly.bin.gz / .json), but from the
public NCAR copy of ERA5 on AWS, which needs no account (the Copernicus registration refused us,
2026-11-22).

Source
  NSF NCAR Curated ECMWF Reanalysis 5 (ERA5), AWS Open Data, s3://nsf-ncar-era5 (us-west-2), no sign-in.
  Hourly 2 m temperature on the 0.25° grid, one NetCDF file per month (RDA ds633.0, e5.oper.an.sfc,
  parameter 128_167_2t). ERA5: Hersbach et al. (2020), Copernicus C3S, licence CC-BY 4.0.
  The monthly mean is the mean of the month's hours, as the C3S "monthly averaged reanalysis" is.

Usage
  python3 tool/climate_build_ncar.py year <YYYY> <out.npz>   the 12 monthly means of one year
  python3 tool/climate_build_ncar.py merge <folder of .npz> <out folder>
                                                              the means of the 10 years up to
                                                              CLIMATE_LAST_YEAR (2016-2025 without it),
                                                              written as climate_build.py writes them
"""
import glob
import os
import subprocess
import sys
import tempfile

import numpy as np
from netCDF4 import Dataset

from climate_build import YEARS, write_outputs

BUCKET = "nsf-ncar-era5"
PREFIX = "e5.oper.an.sfc"
AWS = ["aws", "s3", "--no-sign-request", "--region", "us-west-2"]
SOURCE = ("ERA5 hourly 2 m temperature, monthly means of the hours, from the NSF NCAR copy on AWS Open Data "
          "(s3://nsf-ncar-era5, RDA ds633.0); Copernicus C3S, CC-BY 4.0")
STEP = 0.25


def key_for(year, month):
    """The 2 m temperature file of a month; the bucket is listed rather than the name guessed."""
    folder = f"{PREFIX}/{year}{month:02d}/"
    out = subprocess.run(AWS + ["ls", f"s3://{BUCKET}/{folder}"], capture_output=True, text=True, check=True).stdout
    names = [line.split()[-1] for line in out.splitlines() if line.strip()]
    hits = [n for n in names if "_2t." in n and n.endswith(".nc")]
    if len(hits) != 1:
        raise SystemExit(f"{folder}: expected one 2t file, found {hits or names[:20]}")
    return folder + hits[0]


def temperature_variable(ds):
    for name, v in ds.variables.items():
        if v.ndim == 3 and "2T" in name.upper():
            return v
    raise SystemExit(f"no 2 m temperature variable in {list(ds.variables)}")


def month_mean(path):
    """Mean of the hours, °C, rows from 90° N, columns from 0° E."""
    ds = Dataset(path)
    v = temperature_variable(ds)
    v.set_auto_mask(True)
    lat = ds.variables["latitude"][:]
    lon = ds.variables["longitude"][:]
    assert len(lat) == 721 and len(lon) == 1440, (len(lat), len(lon))
    assert abs(lon[0]) < 1e-6 and abs(abs(lat[1] - lat[0]) - STEP) < 1e-6, (lat[0], lon[0])
    total = np.zeros((721, 1440))
    count = np.zeros((721, 1440))
    for i in range(0, v.shape[0], 24):
        block = v[i:i + 24]
        data = np.ma.getdata(block).astype(np.float64)
        ok = ~np.ma.getmaskarray(block) & np.isfinite(data)
        total += np.where(ok, data, 0).sum(axis=0)
        count += ok.sum(axis=0)
    hours = v.shape[0]
    ds.close()
    with np.errstate(invalid="ignore", divide="ignore"):
        mean = total / count - 273.15
    if lat[0] < lat[-1]:  # south first: turn it round
        mean = mean[::-1]
    return mean.astype(np.float32), hours


def year(y, out):
    means = np.full((12, 721, 1440), np.nan, dtype=np.float32)
    with tempfile.TemporaryDirectory() as tmp:
        for m in range(1, 13):
            key = key_for(y, m)
            local = os.path.join(tmp, "month.nc")
            subprocess.run(AWS + ["cp", "--only-show-errors", f"s3://{BUCKET}/{key}", local], check=True)
            means[m - 1], hours = month_mean(local)
            os.remove(local)
            print(f"{y}-{m:02d}: {key}, {hours} hours, Cluj {means[m - 1][round((90 - 46.77) / STEP), round(23.59 / STEP)]:.1f} °C",
                  flush=True)
    np.savez_compressed(out, means=means, year=y)


def merge(folder, out):
    files = sorted(glob.glob(os.path.join(folder, "**", "*.npz"), recursive=True))
    years = {}
    for f in files:
        with np.load(f) as z:
            years[int(z["year"])] = z["means"]
    missing = sorted(set(YEARS) - set(years))
    assert not missing, f"years missing: {missing}"
    stack = np.stack([years[y] for y in YEARS]).astype(np.float64)  # year, month, row, column
    ok = np.isfinite(stack).all(axis=0)
    mean = np.nanmean(stack, axis=0)
    os.makedirs(out, exist_ok=True)
    write_outputs(mean, ok, STEP, out, SOURCE)


if __name__ == "__main__":
    if sys.argv[1] == "year":
        year(int(sys.argv[2]), sys.argv[3])
    elif sys.argv[1] == "merge":
        merge(sys.argv[2], sys.argv[3])
    else:
        raise SystemExit(__doc__)
