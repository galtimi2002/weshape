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
 *     "areas": [ { "country": "RO", "regions": ["Cluj", "Alba"] } ],
 *     "systems": ["ROOFTOP_PV", "BATTERY"],
 *     "website": "https://solarnord.ro", "phone": "+40 264 123 456",
 *     "about": { "ro": "…", "hu": "…", "en": "…" },
 *     "consent": "2026-12-03", "active": true
 * } ] }
 * </pre>
 */
final class InstallerFile {

    static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,59}");
    /** A picture in the logos folder: no paths, and no SVG (it can carry script). */
    static final Pattern LOGO = Pattern.compile("[a-z0-9][a-z0-9._-]{0,79}\\.(png|jpg|jpeg|webp)");
    static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");
    static final Pattern PHONE = Pattern.compile("\\+?[0-9][0-9 ()./-]{4,28}");
    static final Pattern LANG = Pattern.compile("[a-z]{2}");
    static final int MAX_NAME = 80;
    static final int MAX_ABOUT = 400;

    /** The companies that can be shown, and what was wrong with the others. */
    record Parsed(List<Installer> installers, List<String> problems) {
    }

    private InstallerFile() {
    }

    static Parsed parse(JsonNode root) {
        List<Installer> out = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        JsonNode list = root == null ? null : root.get("companies");
        if (list == null || !list.isArray()) {
            problems.add("the file needs a \"companies\" list");
            return new Parsed(out, problems);
        }
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            JsonNode c = list.get(i);
            String where = "company " + (i + 1);
            try {
                Installer one = company(c);
                if (one == null) continue; // not active
                if (!ids.add(one.id())) throw new IllegalArgumentException("id \"" + one.id() + "\" is used twice");
                out.add(one);
            } catch (IllegalArgumentException e) {
                String id = c.path("id").asText("");
                problems.add(where + (id.isEmpty() ? "" : " (" + id + ")") + ": " + e.getMessage());
            }
        }
        return new Parsed(List.copyOf(out), List.copyOf(problems));
    }

    /** One company, or null when it is switched off ("active": false). */
    private static Installer company(JsonNode c) {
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
                    String region = x.asText("").trim();
                    if (region.isEmpty()) throw new IllegalArgumentException("an empty region in " + country);
                    if (!regions.contains(region)) regions.add(region);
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
