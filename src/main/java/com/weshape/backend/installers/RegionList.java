package com.weshape.backend.installers;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Every country's top-level regions (counties, states, provinces...) with their ISO 3166-2 codes and their
 * names in the app's languages, from Unicode CLDR 49 (regions/, built by tool/regions_build.py). The region
 * list on the installers page offers all of a country's regions, not only those a company names.
 */
@Component
public class RegionList {

    /** One region: its code ("RO-CJ") and its name in the asked language ("Kolozs megye"). */
    public record Region(String code, String name) {
    }

    /** A language with no region names of its own reads these first, before English. */
    private static final Map<String, String> CLOSE = Map.of("lb", "de");

    private final ObjectMapper json;
    private final Map<String, String> types = new HashMap<>();
    private final Map<String, List<String>> codes = new HashMap<>();
    private final Map<String, Map<String, String>> names = new ConcurrentHashMap<>();
    private volatile Map<String, Set<String>> spellings;

    public RegionList(ObjectMapper json) {
        this.json = json;
        JsonNode countries = read("regions/countries.json").get("countries");
        countries.fields().forEachRemaining(e -> {
            types.put(e.getKey(), e.getValue().get("type").asText());
            List<String> list = new ArrayList<>();
            e.getValue().get("regions").forEach(r -> list.add(r.asText()));
            codes.put(e.getKey(), List.copyOf(list));
        });
    }

    /** What this country's regions are called (county, state, land, province...), or null when it has none. */
    public String type(String country) {
        return types.get(country);
    }

    /** Is this a region of this country? */
    public boolean has(String country, String code) {
        return codes.getOrDefault(country, List.of()).contains(code);
    }

    /** The region's name in this language, else in a close language, else in English. */
    public String name(String code, String lang) {
        String n = lang == null ? null : names(lang).get(code);
        if (n == null && lang != null && CLOSE.containsKey(lang)) n = names(CLOSE.get(lang)).get(code);
        if (n == null) n = names("en").get(code);
        return n == null ? code : n;
    }

    /** All of the country's regions, by name in alphabetical order for this language. */
    public List<Region> regions(String country, String lang) {
        return sorted(codes.getOrDefault(country, List.of()), lang);
    }

    /** These regions with their names, alphabetical for this language. */
    public List<Region> sorted(List<String> regionCodes, String lang) {
        Collator byName = InstallerDirectory.collator(lang);
        List<Region> out = new ArrayList<>();
        for (String c : regionCodes) out.add(new Region(c, name(c, lang)));
        out.sort(Comparator.comparing(Region::name, byName).thenComparing(Region::code));
        return out;
    }

    /**
     * Does a name written in the companies file look like this region in any language? "Cluj", "Kolozs" and
     * "Județul Cluj" all fit RO-CJ. Only a hint for whoever fills in the file: the code is what counts.
     */
    public boolean fits(String code, String written) {
        String w = plain(written);
        if (w.isEmpty()) return false;
        for (String known : spellings().getOrDefault(code, Set.of())) {
            if (known.contains(w) || w.contains(known)) return true;
        }
        return false;
    }

    private Map<String, Set<String>> spellings() {
        if (spellings == null) {
            Map<String, Set<String>> out = new HashMap<>();
            for (String lang : languages()) {
                names(lang).forEach((code, n) -> out.computeIfAbsent(code, k -> new java.util.HashSet<>()).add(plain(n)));
            }
            spellings = out;
        }
        return spellings;
    }

    private static List<String> languages() {
        return List.of(("am ar be bg bn bs ca cs cy da de el en es et eu fa fi fr ga gl ha hi hr hu id is it ja ko lb lt "
                + "lv mk ms mt my nb ne nl pa pl pt ro ru sk sl sq sr sv sw th tl tr uk ur vi yo zh").split(" "));
    }

    /** Lower case, no accents, letters and digits only: "Județul Bistrița-Năsăud" -> "judetulbistritanasaud". */
    static String plain(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "").replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private Map<String, String> names(String lang) {
        return names.computeIfAbsent(lang, l -> {
            if (!InstallerFile.LANG.matcher(l).matches()) return Map.of();
            ClassPathResource r = new ClassPathResource("regions/names/" + l + ".json");
            if (!r.exists()) return Map.of();
            try (InputStream in = r.getInputStream()) {
                return json.readValue(in, new TypeReference<LinkedHashMap<String, String>>() { });
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private JsonNode read(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return json.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing " + path + ": run tool/regions_build.py", e);
        }
    }
}
