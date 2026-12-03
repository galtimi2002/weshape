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

Names say only the name: "Kolozs megye" -> "Kolozs", "Provincia de Buenos Aires" -> "Buenos Aires",
  "Kreis Cluj" -> "Cluj", since the region field already says what the regions are (Gál Timea, 2026-12-01). A name
  that is an adjective or in the genitive keeps its word ("Московская область", "Mazóviai vajdaság").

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


# What region names start or end with when they say what kind of region they are ("Kolozs megye",
# "Provincia de Buenos Aires", "Zürich kanton"). The region field already says it, so the names drop it.

COMMON_SUFFIX = "län oblast county province region district governorate municipality department parish prefecture".split()

PREFIX = {
    "ar": "مقاطعة محافظة بلدية ولاية إقليم إدارة منطقة",
    "be": "правінцыя штат рэгіён прэфектура вобласць",
    "bg": "област",
    "bs": "okrug oblast kotar županija općina",
    "ca": "província regió municipi districte governació departament comtat estat",
    "cs": "občina opština okres prefektura kraj provincie",
    "cy": "talaith bwrdeistref oblast llywodraethiaeth",
    "da": "województwo kanton provincia",
    "de": "provinz departamento oblast region opština gouvernement kreis komitat präfektur woiwodschaft kanton bezirk",
    "es": "provincia municipalidad región distrito gobernación departamento condado estado",
    "fr": "région province gouvernorat district état département comté canton préfecture municipalité",
    "gl": "provincia rexión departamento condado estado distrito",
    "ha": "yankin",
    "hr": "općina oblast okrug županija periferija",
    "id": "provinsi kotamadya departemen region distrik kegubernuran kabupaten wilayah prefektur kanton|negara bagian",
    "it": "provincia regione distretto dipartimento governatorato prefettura contea cantone comune stato",
    "mk": "општина",
    "ms": "wilayah daerah kawasan perbandaran negeri|wilayah pentadbiran",
    "nb": "guvernementet",
    "nl": "oblast changwat district kanton woiwodschap provincie regio",
    "pl": "prowincja gmina region obwód dystrykt rejon województwo hrabstwo kanton prefektura stan",
    "pt": "município região oblast província distrito condado estado prefeitura",
    "ro": "provincia regiunea districtul comuna guvernoratul departamentul județul cantonul prefectura statul comitatul",
    "sl": "občina provinca guvernat departamento kanton prefektura",
    "sq": "komuna qarku provinca raionul kantoni rajoni",
    "sr": "општина покрајина провинција кантон војводство",
    "sv": "departamento guvernementet región parish",
    "sw": "mkoa wilaya jimbo",
    "uk": "провінція регіон префектура парафія район муніципалітет",
    "ur": "صوبہ محافظہ بلدیہ",
    "vi": "tỉnh quận hạt bang vùng huyện|khu tự trị|đô thị|khu vực",
    "yo": "ìpínlẹ̀ agbègbè",
    "fa": "استان شهرستان شهرداری ناحیه منطقه ایالت",
}

SUFFIX = {
    "am": "ክልል",
    "ar": "أوبلاست",
    "be": "вобласць край раён акруга рэгіён",
    "bg": "област окръг район провинция край регион",
    "bn": "প্রদেশ অঞ্চল পৌরসভা জেলা বিভাগ কাউন্টি",
    "bs": "oblast okrug kraj županija vojvodstvo",
    "cs": "oblast provincie kraj župa okruh",
    "de": "kraj",
    "en": "oblysy division",
    "et": "provints piirkond maakond osariik ringkond vald",
    "eu": "probintzia eskualdea konderria departamendua oblasta udalerria",
    "fi": "kunta alue maakunta piirikunta lääni provinssi osavaltio",
    "hi": "प्रांत प्रान्त जिला नगरपालिका क्षेत्र विभाग",
    "hr": "rajon županija okrug kraj",
    "hu": "megye vármegye tartomány község kormányzóság terület járás régió kanton körzet kerület prefektúra állam vajdaság",
    "ko": "주 구 현 성 지방 자치제 도",
    "mk": "област крај округ жупанија војводство",
    "nb": "kommune fylke prestegjeld provins",
    "ne": "जिल्ला प्रदेश प्रान्त क्षेत्र विभाग",
    "nl": "novads",
    "pa": "ਸੂਬਾ ਪ੍ਰਾਂਤ",
    "pl": "županija",
    "ru": "область район край провинция округ регион",
    "sk": "oblasť župa kraj vojvodstvo",
    "sl": "okraj županija",
    "sr": "област рејон округ крај жупанија",
    "sv": "kommun prefektur",
    "tr": "bölgesi ili belediyesi eyaleti",
    "uk": "область район край провінція жупанія",
    "ur": "صوبہ علاقہ ضلع کاؤنٹی محکمہ میونسپلٹی",
}

# Written without spaces: the kind is the last characters. Longest first; never 州 alone after two
# characters or fewer (贵州 is a name, not "贵 state"), never 道 (北海道).
CJK_SUFFIX = {
    "zh": ["特别行政区", "特別行政區", "自治区", "自治區", "省", "县", "縣", "州", "区", "區", "市"],
    "ja": ["県", "府", "都", "州", "省"],
}

# A name that is an adjective or in the genitive needs its kind: "Московская область", not "Московская";
# "Mazóviai vajdaság", "Uudenmaan maakunta". Such names keep the word.
ADJECTIVE = {
    "ru": r"(ая|ий|ый|ой|ое|ские|ская|ский)$", "uk": r"(ька|ський|ська|ий|а)$", "be": r"(ая|кая|скі|ская|ы|і)$",
    "bg": r"(ска|ски|ско|на|ен)$", "sr": r"(ска|ски|ско|чка|шка)$", "mk": r"(ска|ски|ско|чка)$",
    "cs": r"(ský|ská|ské|cký|cká|cké|ný|ná|né)$", "sk": r"(ský|ská|ské|cký|cká|cké|ný|ná|né)$",
    "pl": r"(skie|ckie|zkie|kie|ska|ski|cka|cki|zka|zki)$", "sl": r"(ska|ski|sko|čka|ška)$", "hr": r"(ska|ski|sko|čka|ška)$",
    "bs": r"(ska|ski|sko|čka|ška)$", "hu": r"i$", "fi": r"n$", "et": r"$^",
}


# Words between the kind and the name: "Provincia de Buenos Aires", "Région du Centre".
LINK = {"de", "del", "de la", "du", "des", "d'", "d’", "di", "della", "dello", "do", "da", "dos", "das", "of", "e", "a"}


def _words(lang, table):
    raw = table.get(lang, "")
    if not raw:
        return []
    first, *multi = raw.split("|")
    return sorted(set(first.split()) | set(multi), key=len, reverse=True)


# These kinds go even after an adjective-looking name: "Mehedinți megye" -> "Mehedinți".
ALWAYS = {"hu": {"megye", "vármegye", "kanton", "község", "állam", "tartomány", "régió"}}


def _adjective(rest, lang, kind=""):
    if kind.lower() in ALWAYS.get(lang, ()):
        return False
    rule = ADJECTIVE.get(lang)
    return bool(rule) and bool(re.search(rule, rest.split()[-1].lower()))


def clean(name, lang):
    """The name without the kind of region: "Kolozs megye" -> "Kolozs", "Provincia de X" -> "X"."""
    n = re.sub(r"\s*[(（][^)）]*[)）]\s*$", "", name).strip() or name
    low = n.lower()
    for w in _words(lang, PREFIX):
        if low.startswith(w + " "):
            rest = n[len(w) + 1:]
            for link in sorted(LINK, key=len, reverse=True):
                if rest.lower().startswith(link + " ") or (link.endswith(("'", "’")) and rest.lower().startswith(link)):
                    rest = rest[len(link):].lstrip()
                    break
            if len(rest) >= 2 and not _adjective(rest, lang):
                n = rest
            break
    low = n.lower()
    suffixes = _words(lang, SUFFIX) + (COMMON_SUFFIX if lang not in CJK_SUFFIX else [])
    for w in sorted(set(suffixes), key=len, reverse=True):
        if low.endswith(" " + w) and len(n) - len(w) - 1 >= 2:
            rest = n[: -len(w) - 1].rstrip(" ,-")
            if not _adjective(rest, lang, w):
                n = rest
            break
    for w in CJK_SUFFIX.get(lang, []):
        if n.endswith(w) and len(n) - len(w) >= 2:
            n = n[: -len(w)]
            break
    return n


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

    en = {c: clean(n, "en") for c, n in names(os.path.join(cldr, "common/subdivisions/en.xml")).items()}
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
        found = {c: clean(n, lang) for c, n in (names(path) if os.path.exists(path) else {}).items()}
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
