package com.weshape.backend.installers;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * The installing companies, from the companies file. By default the file that ships with the backend
 * (installers/companies.json, logos in installers/logos/); INSTALLERS_FILE points at another one, for example
 * a mounted file on the server, whose logos sit in a "logos" folder next to it. A file outside the backend is
 * read again when it changes, so a company can be added without a new deploy.
 */
@Component
public class InstallerDirectory {

    private static final Logger log = LoggerFactory.getLogger(InstallerDirectory.class);
    static final String BUILT_IN = "installers/companies.json";

    private final ObjectMapper json;
    private final RegionList regionList;
    private final Path file;
    private volatile List<Installer> all = List.of();
    private volatile long readAt = Long.MIN_VALUE;

    public InstallerDirectory(ObjectMapper json, RegionList regionList,
                              @Value("${weshape.installers.file:}") String file) {
        this.json = json;
        this.regionList = regionList;
        this.file = file == null || file.isBlank() ? null : Path.of(file.trim());
        load();
    }

    /** Every listed company, in no particular order. */
    public List<Installer> all() {
        if (file != null) {
            try {
                if (Files.getLastModifiedTime(file).toMillis() != readAt) load();
            } catch (IOException e) {
                // Keep the last good list.
            }
        }
        return all;
    }

    /**
     * The companies working in this country, in this region (its code, "RO-CJ"; null: any) and putting in at least one of
     * these systems (empty: any), by name in alphabetical order for this language.
     */
    public List<Installer> find(String country, String region, Set<InstallerSystem> systems, String lang) {
        List<Installer> out = new ArrayList<>();
        for (Installer c : all()) {
            Installer.Area a = c.in(country);
            if (a == null) continue;
            if (region != null && !a.wholeCountry() && a.regions().stream().noneMatch(region::equalsIgnoreCase)) continue;
            if (!systems.isEmpty() && c.systems().stream().noneMatch(systems::contains)) continue;
            out.add(c);
        }
        Collator byName = collator(lang);
        out.sort(Comparator.comparing(Installer::name, byName).thenComparing(Installer::id));
        return out;
    }

    /** All of the country's regions, with or without companies, alphabetical: what the region list offers. */
    public List<RegionList.Region> regions(String country, String lang) {
        return regionList.regions(country, lang);
    }

    /** A logo's bytes, or null when there is no such picture. */
    public byte[] logo(String name) {
        if (!InstallerFile.LOGO.matcher(name).matches()) return null;
        try {
            if (file != null) {
                Path p = file.toAbsolutePath().getParent().resolve("logos").resolve(name);
                return Files.isRegularFile(p) ? Files.readAllBytes(p) : null;
            }
            ClassPathResource r = new ClassPathResource("installers/logos/" + name);
            if (!r.exists()) return null;
            try (InputStream in = r.getInputStream()) {
                return in.readAllBytes();
            }
        } catch (IOException e) {
            return null;
        }
    }

    static Collator collator(String lang) {
        Collator c = Collator.getInstance(lang == null ? Locale.ROOT : Locale.forLanguageTag(lang));
        c.setStrength(Collator.SECONDARY);
        return c;
    }

    private synchronized void load() {
        try {
            InstallerFile.Parsed parsed;
            if (file != null) {
                long modified = Files.getLastModifiedTime(file).toMillis();
                try (InputStream in = Files.newInputStream(file)) {
                    parsed = InstallerFile.parse(json.readTree(in), regionList);
                }
                readAt = modified;
            } else {
                ClassPathResource r = new ClassPathResource(BUILT_IN);
                if (!r.exists()) {
                    log.warn("No {}: no installers are listed", BUILT_IN);
                    return;
                }
                try (InputStream in = r.getInputStream()) {
                    parsed = InstallerFile.parse(json.readTree(in), regionList);
                }
            }
            parsed.problems().forEach(p -> log.warn("Installers file: {}", p));
            parsed.warnings().forEach(w -> log.warn("Installers file, listed anyway: {}", w));
            all = parsed.installers();
            log.info("Installers: {} companies listed", all.size());
        } catch (IOException e) {
            log.warn("Installers file could not be read: {}", e.getMessage());
        }
    }
}
