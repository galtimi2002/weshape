package com.weshape.backend.installers;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One installing company, as written in the companies file. Only companies that agreed to be listed are
 * in it (consent: the day they agreed); while the app is in testing the listing is free.
 *
 * @param id      short unique name, lower case: "solarnord"
 * @param logo    a picture's file name in the logos folder next to the file, or null
 * @param areas   where the company works: a country and its regions by code ("RO-CJ"); no regions: the whole country
 * @param about   a short text about the company, by language code ("ro", "hu", "en"…)
 */
public record Installer(String id, String name, String logo, List<Area> areas, Set<InstallerSystem> systems,
                        String website, String phone, Map<String, String> about, LocalDate consent) {

    /** A country (two-letter ISO code, upper case) and its regions (ISO 3166-2 codes); an empty list is the whole country. */
    public record Area(String country, List<String> regions) {

        public boolean wholeCountry() {
            return regions.isEmpty();
        }
    }

    /** The area in this country, or null when the company does not work there. */
    public Area in(String country) {
        for (Area a : areas) {
            if (a.country().equalsIgnoreCase(country)) return a;
        }
        return null;
    }

    /** The text about the company in this language, else English, else the first one written. */
    public String about(String lang) {
        if (about.isEmpty()) return null;
        if (lang != null && about.containsKey(lang)) return about.get(lang);
        if (about.containsKey("en")) return about.get("en");
        return about.values().iterator().next();
    }
}
