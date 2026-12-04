package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * What powers each use today, as the person ticked it (Gál Timea, 2026-12-04, agreed with the engineer):
 * {@code "powers": {"hotWater": ["mains"], "cooking": ["gasBottles", "wood"], ...}}. With it nothing is
 * assumed about which source does what (water heated with electricity, or boiled on the stove). Answers
 * from before it have no {@code powers}: then the old assumptions stay ({@link #known}).
 *
 * <p>Uses: appliances, cooking, heating, cooling, hotWater, car, pool, pumping. Powers: mains, generator,
 * solarPanels, pipedGas, gasBottles, wood, pellets, district, stove (boiled on the cooking stove),
 * solarWater (a solar water heater), heatPump, byHand.
 */
public final class Powers {

    public static final Set<String> USES =
            Set.of("appliances", "cooking", "heating", "cooling", "hotWater", "car", "pool", "pumping");
    public static final Set<String> POWERS = Set.of("mains", "generator", "solarPanels", "pipedGas", "gasBottles",
            "wood", "pellets", "district", "stove", "solarWater", "heatPump", "byHand");

    private Powers() {
    }

    /** True when the answers say what powers each use. */
    public static boolean known(JsonNode answers) {
        JsonNode p = answers == null ? null : answers.get("powers");
        return p != null && p.isObject() && p.size() > 0;
    }

    /** What powers {@code use} today; a hot water "boiled on the stove" counts what the cooking runs on. */
    public static Set<String> of(JsonNode answers, String use) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = answers == null ? null : answers.path("powers").get(use);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        if ("hotWater".equals(use) && out.remove("stove")) out.addAll(of(answers, "cooking"));
        return out;
    }
}
