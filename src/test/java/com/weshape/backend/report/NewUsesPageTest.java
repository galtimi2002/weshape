package com.weshape.backend.report;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.model.UnitSystem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Charging the car and pumping water: what is known, the rest coming soon (Gál Timea, 2026-12-05). */
class NewUsesPageTest {

    private static final ObjectMapper M = new ObjectMapper();
    private final ReportFormat f = new ReportFormat("GB", UnitSystem.METRIC, "GBP");

    @Test
    @DisplayName("no car and no pumping: no page")
    void none() {
        ObjectNode a = M.createObjectNode();
        a.putArray("uses").add("heating");
        assertThat(new NewUsesPage(a, f).html()).isNull();
    }

    @Test
    @DisplayName("KAN-340: cooking ticked as new: how often, the people and its electricity a year")
    void cooking() {
        ObjectNode a = M.createObjectNode();
        a.putArray("uses").add("cooking");
        a.putObject("powers").putArray("cooking");
        a.with("powers").putArray("appliances").add("mains");
        a.put("people", 4).put("cookOften", "once");
        String html = new NewUsesPage(a, f).html();
        assertThat(html).contains("<h1>Cooking</h1>").contains("once a day").contains("700 kWh")
                .contains("added to the electricity the solar options are sized for");
        a.with("powers").putArray("cooking").add("mains");
        assertThat(new NewUsesPage(a, f).html()).isNull();
    }

    @Test
    @DisplayName("pumping: the water a day, a tank for three days, the pump's electricity from its power and hours")
    void pump() {
        ObjectNode a = M.createObjectNode();
        a.putArray("uses").add("pumping");
        a.put("pumpSource", "well").put("pumpLitresDay", 450).put("pumpByPower", true).put("pumpWatts", 750).put("pumpHours", 2);
        String html = new NewUsesPage(a, f).html();
        assertThat(html).contains("Pumping water").contains("450").contains("1,400").contains("3 days")
                .contains("550").contains("coming soon");
    }

    @Test
    @DisplayName("a car: the driving and where it is charged; the share and the cost of 60 km coming soon")
    void car() {
        ObjectNode a = M.createObjectNode();
        a.putArray("uses").add("car");
        a.put("carHave", true).put("carKmYear", 12000).put("carCharge", "mixed");
        String html = new NewUsesPage(a, f).html();
        assertThat(html).contains("Charging the car").contains("12,000").contains("about half each")
                .contains("60 km").contains("coming soon");
    }
}
