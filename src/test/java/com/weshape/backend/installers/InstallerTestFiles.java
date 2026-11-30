package com.weshape.backend.installers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** A companies file and a logo for the tests. */
final class InstallerTestFiles {

    /** Four companies: two in Cluj, one in all of Romania, one in Hungary only; one switched off. */
    static final String COMPANIES = """
            { "companies": [
              { "id": "solarnord", "name": "SolarNord SRL", "logo": "solarnord.png",
                "areas": [ { "country": "RO", "regions": [ {"code": "RO-CJ", "name": "Cluj"}, {"code": "RO-AB", "name": "Alba"} ] } ],
                "systems": ["ROOFTOP_PV", "PLUG_IN_PV", "BATTERY"],
                "website": "https://solarnord.ro", "phone": "+40 264 123 456",
                "about": { "ro": "Panouri solare din 2015.", "en": "Solar panels since 2015." },
                "consent": "2026-12-01" },
              { "id": "calor-verde", "name": "Calor Verde",
                "areas": [ { "country": "RO", "regions": [ {"code": "RO-CJ", "name": "Kolozs"}, {"code": "RO-MS", "name": "Mureș"} ] } ],
                "systems": ["AIR_HEAT_PUMP", "PELLET_BOILER"],
                "phone": "+40 265 987 654", "consent": "2026-12-02" },
              { "id": "aer-cald", "name": "Aer Cald",
                "areas": [ { "country": "RO" }, { "country": "HU", "regions": [ {"code": "HU-HB", "name": "Hajdú-Bihar"} ] } ],
                "systems": ["AIR_HEAT_PUMP"],
                "website": "https://aercald.ro", "about": { "hu": "Hőszivattyúk." },
                "consent": "2026-12-02" },
              { "id": "napfeny", "name": "Napfény Kft.",
                "areas": [ { "country": "HU", "regions": [ {"code": "HU-BU", "name": "Budapest"} ] } ],
                "systems": ["ROOFTOP_PV"], "website": "https://napfeny.hu", "consent": "2026-12-03" },
              { "id": "old", "name": "Old Firm", "active": false,
                "areas": [ { "country": "RO" } ], "systems": ["ROOFTOP_PV"],
                "website": "https://old.ro", "consent": "2026-11-01" }
            ] }
            """;

    /** The first bytes of a PNG file: enough for serving. */
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};

    private InstallerTestFiles() {
    }

    /** Writes the companies file and its logos folder into dir; returns the file. */
    static Path write(Path dir) throws IOException {
        Path file = dir.resolve("companies.json");
        Files.writeString(file, COMPANIES);
        Files.createDirectories(dir.resolve("logos"));
        Files.write(dir.resolve("logos").resolve("solarnord.png"), PNG);
        return file;
    }
}
