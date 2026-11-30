package com.weshape.backend.installers;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Companies file")
class InstallerFileTest {

    private static final RegionList REGIONS = new RegionList(new ObjectMapper());
    private final ObjectMapper json = new ObjectMapper();

    private InstallerFile.Parsed parse(String text) throws Exception {
        return InstallerFile.parse(json.readTree(text), REGIONS);
    }

    /** One company with every field right, with one field replaced by the given JSON (null: left out). */
    private String company(String field, String value) throws Exception {
        ObjectNode c = (ObjectNode) json.readTree("""
                {"id":"acme","name":"Acme","logo":"acme.png",
                 "areas":[{"country":"RO","regions":[{"code":"RO-CJ","name":"Cluj"}]}],
                 "systems":["ROOFTOP_PV"],"website":"https://acme.ro","phone":"+40 264 000 000",
                 "about":{"ro":"Panouri."},"consent":"2026-12-01"}""");
        if (field != null) {
            if (value == null) c.remove(field);
            else c.set(field, json.readTree(value));
        }
        return "{\"companies\":[" + json.writeValueAsString(c) + "]}";
    }

    @Test
    @DisplayName("reads every field of a company")
    void reads() throws Exception {
        InstallerFile.Parsed p = parse(InstallerTestFiles.COMPANIES);
        assertThat(p.problems()).isEmpty();
        assertThat(p.warnings()).isEmpty();
        assertThat(p.installers()).extracting(Installer::id).containsExactly("solarnord", "calor-verde", "aer-cald", "napfeny");
        Installer s = p.installers().get(0);
        assertThat(s.name()).isEqualTo("SolarNord SRL");
        assertThat(s.logo()).isEqualTo("solarnord.png");
        assertThat(s.in("RO").regions()).containsExactly("RO-CJ", "RO-AB");
        assertThat(s.in("HU")).isNull();
        assertThat(s.systems()).containsExactlyInAnyOrder(InstallerSystem.ROOFTOP_PV, InstallerSystem.PLUG_IN_PV, InstallerSystem.BATTERY);
        assertThat(s.consent()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(p.installers().get(2).in("RO").wholeCountry()).isTrue();
    }

    @Test
    @DisplayName("a company switched off is not listed, and is not a problem")
    void inactive() throws Exception {
        assertThat(parse(InstallerTestFiles.COMPANIES).installers()).extracting(Installer::id).doesNotContain("old");
    }

    @Test
    @DisplayName("the text about a company: the language asked, else English, else the first written")
    void about() throws Exception {
        InstallerFile.Parsed p = parse(InstallerTestFiles.COMPANIES);
        Installer s = p.installers().get(0);
        assertThat(s.about("ro")).isEqualTo("Panouri solare din 2015.");
        assertThat(s.about("de")).isEqualTo("Solar panels since 2015.");
        assertThat(p.installers().get(2).about("ro")).isEqualTo("Hőszivattyúk.");
        assertThat(p.installers().get(1).about("ro")).isNull();
    }

    @Test
    @DisplayName("a company with a mistake is left out, the others stay, and the mistake is named")
    void mistakes() throws Exception {
        assertThat(parse(company(null, null)).problems()).isEmpty();
        String[][] wrong = {
                {"id", "\"Acme Ltd\""}, {"id", null}, {"name", null},
                {"logo", "\"../secret.png\""}, {"logo", "\"acme.svg\""},
                {"areas", "[]"}, {"areas", "[{\"country\":\"Romania\"}]"},
                {"areas", "[{\"country\":\"RO\",\"regions\":[\"Cluj\"]}]"},
                {"areas", "[{\"country\":\"RO\",\"regions\":[{\"code\":\"RO-XX\",\"name\":\"Cluj\"}]}]"},
                {"areas", "[{\"country\":\"RO\",\"regions\":[{\"code\":\"HU-PE\",\"name\":\"Pest\"}]}]"},
                {"areas", "[{\"country\":\"RO\",\"regions\":[{\"code\":\"RO-CJ\"}]}]"},
                {"systems", "[]"}, {"systems", "[\"CLEAN_COOKING\"]"}, {"systems", "[\"NUCLEAR\"]"},
                {"website", "\"javascript:alert(1)\""}, {"phone", "\"call us\""},
                {"about", "{\"Romanian\":\"Panouri.\"}"}, {"consent", "\"soon\""}, {"consent", null},
        };
        for (String[] w : wrong) {
            InstallerFile.Parsed p = parse(company(w[0], w[1]));
            assertThat(p.installers()).as(w[0] + " = " + w[1]).isEmpty();
            assertThat(p.problems()).as(w[0] + " = " + w[1]).hasSize(1);
        }
    }

    @Test
    @DisplayName("a region is its code with its name in any language; a name not fitting the code is only a warning")
    void regions() throws Exception {
        for (String name : new String[] {"Cluj", "Kolozs megye", "Județul Cluj", "cluj"}) {
            InstallerFile.Parsed p = parse(company("areas", "[{\"country\":\"RO\",\"regions\":[{\"code\":\"ro-cj\",\"name\":\"" + name + "\"}]}]"));
            assertThat(p.installers()).as(name).singleElement().extracting(i -> i.in("RO").regions()).isEqualTo(java.util.List.of("RO-CJ"));
            assertThat(p.warnings()).as(name).isEmpty();
        }
        InstallerFile.Parsed p = parse(company("areas", "[{\"country\":\"RO\",\"regions\":[{\"code\":\"RO-CJ\",\"name\":\"Alba\"}]}]"));
        assertThat(p.installers()).hasSize(1);
        assertThat(p.problems()).isEmpty();
        assertThat(p.warnings()).singleElement().asString().contains("RO-CJ").contains("Cluj").contains("Alba");
    }

    @Test
    @DisplayName("needs a website or a phone; one of them is enough")
    void contact() throws Exception {
        assertThat(parse(company("website", null)).installers()).hasSize(1);
        ObjectNode c = (ObjectNode) json.readTree(company("website", null)).get("companies").get(0);
        c.remove("phone");
        assertThat(parse("{\"companies\":[" + json.writeValueAsString(c) + "]}").installers()).isEmpty();
    }

    @Test
    @DisplayName("the same id twice: the second is left out")
    void duplicate() throws Exception {
        String one = company(null, null);
        String body = one.substring(one.indexOf('[') + 1, one.lastIndexOf(']'));
        InstallerFile.Parsed p = parse("{\"companies\":[" + body + "," + body + "]}");
        assertThat(p.installers()).hasSize(1);
        assertThat(p.problems()).singleElement().asString().contains("twice");
    }

    @Test
    @DisplayName("an empty file or one without the list lists nobody")
    void empty() throws Exception {
        assertThat(parse("{\"companies\":[]}").installers()).isEmpty();
        assertThat(parse("{}").problems()).hasSize(1);
    }
}
