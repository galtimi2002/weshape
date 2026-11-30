package com.weshape.backend.installers;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Installers directory")
class InstallerDirectoryTest {

    private static final RegionList REGIONS = new RegionList(new ObjectMapper());

    @TempDir Path dir;
    private Path file;
    private InstallerDirectory directory;

    @BeforeEach
    void setUp() throws Exception {
        file = InstallerTestFiles.write(dir);
        directory = new InstallerDirectory(new ObjectMapper(), REGIONS, file.toString());
    }

    private static Set<InstallerSystem> none() {
        return EnumSet.noneOf(InstallerSystem.class);
    }

    @Test
    @DisplayName("with only the country set: every company working there, alphabetical")
    void country() {
        assertThat(directory.find("RO", null, none(), "hu")).extracting(Installer::name)
                .containsExactly("Aer Cald", "Calor Verde", "SolarNord SRL");
        assertThat(directory.find("HU", null, none(), "hu")).extracting(Installer::name)
                .containsExactly("Aer Cald", "Napfény Kft.");
        assertThat(directory.find("DE", null, none(), "hu")).isEmpty();
    }

    @Test
    @DisplayName("a region keeps its companies and those working in the whole country, still alphabetical")
    void region() {
        assertThat(directory.find("RO", "RO-AB", none(), null)).extracting(Installer::id).containsExactly("aer-cald", "solarnord");
        assertThat(directory.find("RO", "RO-CJ", none(), null)).extracting(Installer::id)
                .containsExactly("aer-cald", "calor-verde", "solarnord");
        assertThat(directory.find("RO", "RO-MS", none(), null)).extracting(Installer::id).containsExactly("aer-cald", "calor-verde");
        assertThat(directory.find("RO", "RO-TM", none(), null)).as("a county with no company of its own: only the whole-country ones")
                .extracting(Installer::id).containsExactly("aer-cald");
    }

    @Test
    @DisplayName("systems keep the companies putting in at least one of them, still alphabetical")
    void systems() {
        assertThat(directory.find("RO", null, EnumSet.of(InstallerSystem.AIR_HEAT_PUMP), null)).extracting(Installer::id)
                .containsExactly("aer-cald", "calor-verde");
        assertThat(directory.find("RO", null, EnumSet.of(InstallerSystem.BATTERY, InstallerSystem.PELLET_BOILER), null))
                .extracting(Installer::id).containsExactly("calor-verde", "solarnord");
        assertThat(directory.find("RO", "RO-AB", EnumSet.of(InstallerSystem.MICRO_HYDRO), null)).isEmpty();
    }

    @Test
    @DisplayName("alphabetical as the language sorts: Ș after S in Romanian, not after Z")
    void collation() throws Exception {
        Files.writeString(file, """
                { "companies": [
                  { "id": "z", "name": "Zefir", "areas": [{"country":"RO"}], "systems":["SMALL_WIND"], "website":"https://z.ro", "consent":"2026-12-01" },
                  { "id": "s2", "name": "Ștefan Solar", "areas": [{"country":"RO"}], "systems":["ROOFTOP_PV"], "website":"https://s.ro", "consent":"2026-12-01" },
                  { "id": "s1", "name": "Solaris", "areas": [{"country":"RO"}], "systems":["ROOFTOP_PV"], "website":"https://t.ro", "consent":"2026-12-01" }
                ] }
                """);
        Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + 5000));
        assertThat(directory.find("RO", null, none(), "ro")).extracting(Installer::name)
                .containsExactly("Solaris", "Ștefan Solar", "Zefir");
    }

    @Test
    @DisplayName("the region list: all of the country's regions, with or without companies, alphabetical in the language")
    void regions() {
        var ro = directory.regions("RO", "ro");
        assertThat(ro).hasSize(42).extracting(RegionList.Region::code).contains("RO-CJ", "RO-TM", "RO-B");
        assertThat(ro.get(0)).isEqualTo(new RegionList.Region("RO-AB", "Alba"));
        assertThat(ro).extracting(RegionList.Region::name).isSortedAccordingTo(InstallerDirectory.collator("ro"));
        var hu = directory.regions("HU", "hu");
        assertThat(hu).as("19 counties and Budapest; cities with county rights are in their county")
                .hasSize(20).extracting(RegionList.Region::name)
                .contains("Budapest", "Hajdú-Bihar", "Pest")
                .noneMatch(n -> n.endsWith(" megye"))
                .doesNotContain("Debrecen", "Pécs")
                .isSortedAccordingTo(InstallerDirectory.collator("hu"));
        assertThat(directory.regions("XX", "hu")).isEmpty();
    }

    @Test
    @DisplayName("a changed file is read again, without a restart")
    void reload() throws Exception {
        Files.writeString(file, "{ \"companies\": [] }");
        Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + 5000));
        assertThat(directory.find("RO", null, none(), null)).isEmpty();
    }

    @Test
    @DisplayName("a broken file keeps the last good list")
    void broken() throws Exception {
        Files.writeString(file, "{ not json");
        Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + 5000));
        assertThat(directory.find("RO", null, none(), null)).hasSize(3);
    }

    @Test
    @DisplayName("logos come from the logos folder next to the file, and only plain picture names")
    void logos() {
        assertThat(directory.logo("solarnord.png")).isEqualTo(InstallerTestFiles.PNG);
        assertThat(directory.logo("missing.png")).isNull();
        assertThat(directory.logo("../companies.json")).isNull();
        assertThat(directory.logo("x.svg")).isNull();
    }

    @Test
    @DisplayName("the file shipped with the backend reads without problems")
    void builtIn() {
        InstallerDirectory shipped = new InstallerDirectory(new ObjectMapper(), REGIONS, "");
        assertThat(shipped.all()).isNotNull();
    }
}
