"""Builds the region lists for the installers page: every country's top-level regions (counties,
states, provinces...) with their ISO 3166-2 codes, and their names in the app's languages.

Usage: python3 tool/regions_build.py <CLDR checkout> <out folder>

Source
  Unicode CLDR, release 49 (https://github.com/unicode-org/cldr, tag release-49), Unicode License v3
  (a copy goes next to the data as LICENSE-CLDR.txt):
    common/supplemental/subdivisions.xml  which regions a country is made of (its first level)
    common/subdivisions/<lang>.xml         region names by language
  Get it with:
    git clone --depth 1 --branch release-49 --filter=blob:none --sparse https://github.com/unicode-org/cldr.git
    cd cldr && git sparse-checkout set common/subdivisions common/supplemental

What is left out of a country's list
  - parts that are countries of their own in the app's country list (Puerto Rico for the US, Aruba for
    the Netherlands, New Caledonia for France, Hong Kong for China...);
  - Hungary's 23 cities with county rights: in everyday use a city belongs to its county, and the list
    should be the 19 counties and Budapest.

Writes to <out>:
  countries.json       {"source": ..., "countries": {"RO": {"type": "county", "regions": ["RO-AB", ...]}}}
                       type names the region kind for the field's label in the app:
                       county, state, land, province, region, canton, district, municipality, prefecture
  names/<lang>.json    {"RO-AB": "Alba", ...} for the app's languages and English; a region with no
                       name in a language is shown with its English name
  LICENSE-CLDR.txt     the Unicode License
  region-codes.txt     every country's codes with their English names, for filling in the companies
                       file (it goes to installers/ next to companies.example.json)
The backend reads them in RegionList.java.
"""
import json
import os
import re
import shutil
import sys

# The app's languages (lib/core/i18n/strings) and the CLDR file each one reads.
LANGS = ("am ar be bg bn bs ca cs cy da de el en es et eu fa fi fr ga gl ha hi hr hu id is it ja ko lb lt "
         "lv mk ms mt my nb ne nl pa pl pt ro ru sk sl sq sr sv sw th tl tr uk ur vi yo zh").split()
CLDR_FILE = {"tl": "fil", "nb": "no"}  # Norwegian Bokmål names live in no.xml

# Parts that are countries of their own in the app (they have their own ISO 3166-1 code).
LEFT_OUT = set("""
    usas usgu usmp uspr usum usvi
    nlaw nlbq1 nlbq2 nlbq3 nlcw nlsx
    frbl frcp frmf frnc frpf frpm frtf frwf
    cnhk cnmo cntw
    no21 no22
    hubc hude hudu hueg huer hugy huhv hukm hukv humi hunk huny hups husd husf hush husk husn huss hust
    hutb huvm huze
""".split())

# What a country's regions are called; every other country: region.
TYPES = {
    "county": "RO HU HR LT EE SE NO AL KE LR",
    "state": "US AU IN MX BR NG MY VE SS SD",
    "land": "DE AT",
    "province": "CA PL BG NL AR CN ZA TR KR CU DO EC IR AF PK ID VN TH KH LA ZM ZW MZ AO RW BI NP LK PG SB "
                "PA CR IE AM",
    "canton": "CH LU",
    "district": "PT CY MD RS AZ",
    "municipality": "SI LV MK ME MT",
    "prefecture": "JP",
}
COUNTRY_TYPE = {c: t for t, cs in TYPES.items() for c in cs.split()}


def iso(cldr_code):
    """rocj -> RO-CJ, fr20r -> FR-20R."""
    return cldr_code[:2].upper() + "-" + cldr_code[2:].upper()


def names(path):
    text = open(path, encoding="utf-8").read()
    out = {}
    for code, name in re.findall(r'<subdivision type="([a-z0-9]+)"[^>]*>([^<]+)</subdivision>', text):
        name = (name.replace("&amp;", "&").replace("&apos;", "'").replace("&quot;", '"')
                .rstrip("¹²³⁴⁵⁶⁷⁸⁹").strip())
        if name:
            out[code] = name
    return out


def main(cldr, out):
    sub = open(os.path.join(cldr, "common/supplemental/subdivisions.xml"), encoding="utf-8").read()
    countries = {}
    for country, contains in re.findall(r'<subgroup type="([A-Z]{2})" contains="([^"]+)"', sub):
        if country == "UM":
            continue
        codes = [c for c in contains.split() if c not in LEFT_OUT]
        if codes:
            countries[country] = codes

    en = names(os.path.join(cldr, "common/subdivisions/en.xml"))
    wanted = {c for codes in countries.values() for c in codes}
    missing = sorted(c for c in wanted if c not in en)
    if missing:
        sys.exit("No English name for: " + " ".join(missing))

    os.makedirs(os.path.join(out, "names"), exist_ok=True)
    data = {
        "source": "Unicode CLDR 49, common/supplemental/subdivisions.xml and common/subdivisions; "
                  "Unicode License v3 (LICENSE-CLDR.txt). Built by tool/regions_build.py.",
        "countries": {c: {"type": COUNTRY_TYPE.get(c, "region"), "regions": sorted(iso(x) for x in codes)}
                      for c, codes in sorted(countries.items())},
    }
    with open(os.path.join(out, "countries.json"), "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))

    report = []
    for lang in LANGS:
        path = os.path.join(cldr, "common/subdivisions", CLDR_FILE.get(lang, lang) + ".xml")
        found = names(path) if os.path.exists(path) else {}
        own = {iso(c): found[c] for c in sorted(wanted) if c in found and (lang == "en" or found[c] != en[c])}
        if lang == "en":
            own = {iso(c): en[c] for c in sorted(wanted)}
        with open(os.path.join(out, "names", lang + ".json"), "w", encoding="utf-8") as f:
            json.dump(own, f, ensure_ascii=False, separators=(",", ":"), sort_keys=True)
        report.append(f"{lang}:{len(own)}")

    with open(os.path.join(out, "region-codes.txt"), "w", encoding="utf-8") as f:
        f.write("Region codes for the companies file (installers/companies.json): ISO 3166-2, from Unicode CLDR 49.\n"
                "Write each region as {\"code\": \"RO-CJ\", \"name\": \"Cluj\"}; the name may be in any language.\n"
                "Generated by tool/regions_build.py - do not edit.\n")
        for c, entry in data["countries"].items():
            f.write(f"\n{c} ({entry['type']})\n")
            for code in entry["regions"]:
                f.write(f"  {code:<8} {en[code[:2].lower() + code[3:].lower()]}\n")

    shutil.copy(os.path.join(cldr, "LICENSE"), os.path.join(out, "LICENSE-CLDR.txt"))
    print(len(countries), "countries,", len(wanted), "regions")
    print("names that differ from English:", " ".join(report))


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
