package com.weshape.backend.installers;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reads the companies file (installers/companies.json). A company with a mistake is left out and the
 * mistake reported, so one wrong line never takes the whole list down. The format:
 *
 * <pre>
 * { "companies": [ {
 *     "id": "solarnord", "name": "SolarNord SRL", "logo": "solarnord.png",
 *     "areas": [ { "country": "RO", "regions": [ { "code": "RO-CJ", "name": "Cluj" },
 *                                                { "code": "RO-AB", "name": "Alba" } ] } ],
 *     "systems": ["ROOFTOP_PV", "BATTERY"],
 *     "website": "https://solarnord.ro", "phone": "+40 264 123 456",
 *     "about": { "ro": "…", "hu": "…", "en": "…" },
 *     "consent": "2026-12-03", "active": true
 * } ] }
 * </pre>
 *
 * A region is its ISO 3166-2 code (installers/region-codes.txt lists them) with its name beside it, so the file
 * stays readable; the code is what counts. A name that does not look like the code's region is a warning, and
 * the company is still listed.
 */
final class InstallerFile {

    static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,59}");
    /** A picture in the logos folder: no paths, and no SVG (it can carry script). */
    static final Pattern LOGO = Pattern.compile("[a-z0-9][a-z0-9._-]{0,79}\\.(png|jpg|jpeg|webp)");
    static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");
    static final Pattern PHONE = Pattern.compile("\\+?[0-9][0-9 ()./-]{4,28}");
    static final Pattern LANG = Pattern.compile("[a-z]{2}");
    static final Pattern REGION = Pattern.compile("[A-Z]{2}-[A-Z0-9]{1,3}");
    static final int MAX_NAME = 80;
    static final int MAX_ABOUT = 400;

    /** The companies that can be shown, what was wrong with the others, and what looks odd in the ones kept. */
    record Parsed(List<Installer> installers, List<String> problems, List<String> warnings) {
    }

    private InstallerFile() {
    }

    static Parsed parse(JsonNode root, RegionList regionList) {
        List<Installer> out = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        JsonNode list = root == null ? null : root.get("companies");
        if (list == null || !list.isArray()) {
            problems.add("the file needs a \"companies\" list");
            return new Parsed(out, problems, warnings);
        }
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            JsonNode c = list.get(i);
            String where = "company " + (i + 1);
            try {
                List<String> odd = new ArrayList<>();
                Installer one = company(c, regionList, odd);
                if (one == null) continue; // not active
                if (!ids.add(one.id())) throw new IllegalArgumentException("id \"" + one.id() + "\" is used twice");
                out.add(one);
                odd.forEach(w -> warnings.add(where + " (" + one.id() + "): " + w));
            } catch (IllegalArgumentException e) {
                String id = c.path("id").asText("");
                problems.add(where + (id.isEmpty() ? "" : " (" + id + ")") + ": " + e.getMessage());
            }
        }
        return new Parsed(List.copyOf(out), List.copyOf(problems), List.copyOf(warnings));
    }

    /** One company, or null when it is switched off ("active": false). */
    private static Installer company(JsonNode c, RegionList regionList, List<String> warnings) {
        if (!c.isObject()) throw new IllegalArgumentException("not an object");
        if (!c.path("active").asBoolean(true)) return null;

        String id = text(c, "id");
        if (!ID.matcher(id).matches()) throw new IllegalArgumentException("id must be lower case letters, digits and -");
        String name = text(c, "name");
        if (name.length() > MAX_NAME) throw new IllegalArgumentException("name is longer than " + MAX_NAME);

        String logo = optional(c, "logo");
        if (logo != null && !LOGO.matcher(logo).matches()) {
            throw new IllegalArgumentException("logo must be a png, jpg or webp file name, lower case");
        }

        List<Installer.Area> areas = new ArrayList<>();
        Set<String> countries = new HashSet<>();
        for (JsonNode a : array(c, "areas")) {
            String country = a.path("country").asText("").trim().toUpperCase();
            if (!COUNTRY.matcher(country).matches()) throw new IllegalArgumentException("country must be a two-letter code");
            if (!countries.add(country)) throw new IllegalArgumentException(country + " is listed twice");
            List<String> regions = new ArrayList<>();
            JsonNode r = a.get("regions");
            if (r != null && !r.isNull()) {
                if (!r.isArray()) throw new IllegalArgumentException("regions must be a list");
                for (JsonNode x : r) {
                    if (!x.isObject()) {
                        throw new IllegalArgumentException("a region in " + country
                                + " must be a code with its name: {\"code\": \"RO-CJ\", \"name\": \"Cluj\"}");
                    }
                    String code = x.path("code").asText("").trim().toUpperCase();
                    String regionName = x.path("name").asText("").trim();
                    if (!REGION.matcher(code).matches() || !regionList.has(country, code)) {
                        throw new IllegalArgumentException("\"" + code + "\" is not a region code of " + country
                                + " (see installers/region-codes.txt)");
                    }
                    if (regionName.isEmpty()) throw new IllegalArgumentException(code + " needs its name beside the code");
                    if (!regionList.fits(code, regionName)) {
                        warnings.add("\"" + regionName + "\" does not look like " + code + " (" + regionList.name(code, "en")
                                + "); the code counts");
                    }
                    if (!regions.contains(code)) regions.add(code);
                }
            }
            areas.add(new Installer.Area(country, List.copyOf(regions)));
        }
        if (areas.isEmpty()) throw new IllegalArgumentException("no areas");

        Set<InstallerSystem> systems = EnumSet.noneOf(InstallerSystem.class);
        for (JsonNode s : array(c, "systems")) {
            try {
                systems.add(InstallerSystem.valueOf(s.asText("")));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("unknown system \"" + s.asText("") + "\"");
            }
        }
        if (systems.isEmpty()) throw new IllegalArgumentException("no systems");

        String website = optional(c, "website");
        if (website != null && !website.matches("https?://[^\\s\"'<>]{3,200}")) {
            throw new IllegalArgumentException("website must start with https://");
        }
        String phone = optional(c, "phone");
        if (phone != null && !PHONE.matcher(phone).matches()) throw new IllegalArgumentException("phone is not a phone number");
        if (website == null && phone == null) throw new IllegalArgumentException("needs a website or a phone");

        Map<String, String> about = new LinkedHashMap<>();
        JsonNode ab = c.get("about");
        if (ab != null && !ab.isNull()) {
            if (!ab.isObject()) throw new IllegalArgumentException("about must be texts by language: {\"ro\": \"…\"}");
            ab.fields().forEachRemaining(e -> {
                if (!LANG.matcher(e.getKey()).matches()) throw new IllegalArgumentException("about: \"" + e.getKey() + "\" is not a language code");
                String t = e.getValue().asText("").trim();
                if (t.length() > MAX_ABOUT) throw new IllegalArgumentException("about (" + e.getKey() + ") is longer than " + MAX_ABOUT);
                if (!t.isEmpty()) about.put(e.getKey(), t);
            });
        }

        LocalDate consent;
        try {
            consent = LocalDate.parse(text(c, "consent"));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("consent must be the day they agreed, like 2026-12-03");
        }

        return new Installer(id, name, logo, List.copyOf(areas), EnumSet.copyOf(systems), website, phone,
                java.util.Collections.unmodifiableMap(about), consent);
    }

    private static String text(JsonNode c, String field) {
        String v = c.path(field).asText("").trim();
        if (v.isEmpty()) throw new IllegalArgumentException(field + " is missing");
        return v;
    }

    private static String optional(JsonNode c, String field) {
        JsonNode v = c.get(field);
        if (v == null || v.isNull()) return null;
        String t = v.asText("").trim();
        return t.isEmpty() ? null : t;
    }

    private static JsonNode array(JsonNode c, String field) {
        JsonNode v = c.get(field);
        if (v == null || !v.isArray()) throw new IllegalArgumentException(field + " must be a list");
        return v;
    }
}
