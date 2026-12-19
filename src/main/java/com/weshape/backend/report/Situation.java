package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * "Your situation": what the person told us, in the app's own words (tool/translations.py in the app,
 * English), so the report says back exactly what was chosen. Only what was answered is shown.
 */
public final class Situation {

    /** One line of the box: a short label in capitals and what was answered. */
    public record Fact(String label, String value) {
    }

    private final JsonNode a;
    private final ReportFormat f;

    private Situation(JsonNode answers, ReportFormat format) {
        this.a = answers;
        this.f = format;
    }

    public static List<Fact> of(JsonNode answers, ReportFormat format) {
        return new Situation(answers, format).facts();
    }

    private List<Fact> facts() {
        List<Fact> out = new ArrayList<>();
        add(out, "BUILDING", building());
        add(out, "RENOVATED", renovation());
        add(out, "INSULATION", insulation());
        add(out, "WINDOWS", windows());
        add(out, "ENERGY USED FOR", uses());
        add(out, "ENERGY SOURCES", sources());
        add(out, "POWERED NOW BY", poweredNow());
        add(out, "POWER CUTS", cuts());
        add(out, "FREE SPACE", spaces());
        add(out, "KEPT FREE", keptFree());
        add(out, "OWNERSHIP", ownership());
        add(out, "PRIORITY", priority());
        return out;
    }

    private static void add(List<Fact> out, String label, String value) {
        if (value != null && !value.isBlank()) out.add(new Fact(label, value));
    }

    // ------------------------------------------------------------------ the home

    private String building() {
        List<String> parts = new ArrayList<>();
        switch (text("type")) {
            case "house" -> parts.add("House");
            case "flat" -> parts.add("Flat in a block");
            default -> {
            }
        }
        int floors = (int) num("floors");
        if (floors > 0 && "house".equals(text("type"))) parts.add(floors == 1 ? "1 floor" : floors + " floors");
        if (num("area") > 0) {
            // A flat whose area was not known: worked out from its largest length and width (Gál Timea, 2026-12-16).
            boolean estimated = "flat".equals(text("type")) && a.path("flatFloorAreaUnknown").asBoolean(false);
            parts.add("heated floor area about " + f.area(num("area"))
                    + (estimated ? " (estimated from the largest length and width of the flat)" : ""));
        }
        // More to heat with the green energy, e.g. the attic (Gál Timea, 2026-12-04).
        if (num("areaWanted") > num("area") && num("area") > 0) {
            parts.add("to heat with green energy about " + f.area(num("areaWanted")));
        }
        int people = (int) num("people");
        if (people > 0) parts.add(people == 1 ? "1 person living there" : people + " people living there");
        String era = switch (text("era")) {
            case "before1960" -> "built before 1960";
            case "from1960" -> "built 1960–1990";
            case "from1990" -> "built 1990–2010";
            case "from2010" -> "built after 2010";
            case "unknown" -> "year of building not known";
            default -> null;
        };
        if (era != null) parts.add(era);
        String material = switch (text("material")) {
            case "brick" -> "brick";
            case "aerated" -> "aerated concrete (AAC)";
            case "concreteBlock" -> "concrete blocks";
            case "concrete" -> "concrete or panel";
            case "stone" -> "stone";
            case "earth" -> "earth (adobe, rammed earth, wattle and daub)";
            case "wood" -> "wood";
            case "metal" -> "metal sheet or container";
            case "plant" -> "straw, bamboo or reed";
            case "mixed" -> "mixed materials";
            case "stoneAdobe" -> "stone or adobe";
            case "unknown" -> "material not known";
            default -> null;
        };
        if (material != null) parts.add(material);
        return capitalise(String.join(", ", parts));
    }

    private String renovation() {
        Set<String> done = texts("renovations");
        if (done.contains("none")) return "No major work";
        if (done.contains("unknown")) return "Not known";
        JsonNode ages = a.get("renovationAge");
        List<String> parts = new ArrayList<>();
        for (String r : done) {
            String what = switch (r) {
                case "walls" -> "The walls";
                case "roof" -> "The roof or attic";
                case "windows" -> "The windows";
                case "heating" -> "The heating system";
                default -> null;
            };
            if (what == null) continue;
            String age = ages == null || !ages.has(r) ? null : switch (ages.get(r).asText()) {
                case "recent" -> "in the last 10 years";
                case "middle" -> "10–20 years ago";
                case "old" -> "more than 20 years ago";
                default -> null;
            };
            parts.add(age == null ? what : what + " (" + age + ")");
        }
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    private String insulation() {
        List<String> parts = new ArrayList<>();
        String walls = level(text("wallInsulation"));
        if (walls != null) parts.add("Walls: " + walls);
        String roof = level(text("roofInsulation"));
        if (roof != null) parts.add("roof or attic: " + roof);
        String floor = switch (text("floorInsulation")) {
            case "none" -> "none";
            case "insulated" -> "insulated";
            case "unknown" -> "don’t know";
            default -> null;
        };
        if (a.path("cellar").isBoolean() && !a.path("cellar").asBoolean()) parts.add("no basement");
        else if (floor != null) parts.add("basement: " + floor);
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    private String level(String v) {
        return switch (v) {
            case "none" -> "none";
            case "thin" -> "thin, up to " + f.smallLength(5);
            case "medium" -> "medium, " + f.smallLengths(5, 10);
            case "thick" -> "thick, " + f.smallLength(10) + " or more";
            case "unknown" -> "don’t know";
            default -> null;
        };
    }

    private String windows() {
        return switch (text("windows")) {
            case "single" -> "Single glazed";
            case "doubleOld" -> "Double glazed, older (before 2000)";
            case "doubleNew" -> "Double glazed, newer";
            case "triple" -> "Triple glazed";
            case "mix" -> "A mix";
            case "unknown" -> "Don’t know";
            default -> null;
        };
    }

    private String uses() {
        List<String> parts = new ArrayList<>();
        for (String u : texts("uses")) {
            String s = switch (u) {
                case "appliances" -> "lights, phones and appliances";
                case "cooking" -> "cooking";
                case "heating" -> "heating";
                case "cooling" -> "cooling";
                case "pool" -> "heating a pool";
                case "hotWater" -> "hot water";
                case "car" -> "charging an electric car";
                case "pumping" -> "pumping water";
                default -> null;
            };
            if (s != null) parts.add(s);
        }
        return capitalise(String.join(", ", parts));
    }

    private String sources() {
        List<String> parts = new ArrayList<>();
        for (String s : texts("sources")) {
            String v = switch (s) {
                case "mains" -> "mains electricity";
                case "pipedGas" -> "piped gas";
                case "district" -> "district heating";
                case "gasBottles" -> "gas bottles";
                case "wood" -> "firewood or charcoal";
                case "pellets" -> "pellets";
                // What it runs on, when known (KAN-216, Gál Timea, 2026-12-19).
                case "generator" -> switch (a.path("generatorFuelType").asText("")) {
                    case "diesel" -> "a diesel generator";
                    case "petrol" -> "a petrol generator";
                    default -> "a generator";
                };
                case "nothing" -> "nothing yet";
                default -> null;
            };
            if (v != null) parts.add(v);
        }
        return capitalise(String.join(", ", parts));
    }

    /** What powers each use today (Powers): "Hot water: mains electricity; cooking: gas bottles, firewood". */
    private String poweredNow() {
        if (!Powers.known(a)) return null;
        List<String> rows = new ArrayList<>();
        for (String use : List.of("appliances", "cooking", "heating", "cooling", "hotWater", "car", "pool", "pumping")) {
            JsonNode n = a.path("powers").get(use);
            if (n == null || !n.isArray() || n.isEmpty()) continue;
            List<String> by = new ArrayList<>();
            n.forEach(v -> by.add(switch (v.asText()) {
                case "mains" -> "electricity";
                case "generator" -> "a generator";
                case "solarPanels" -> "solar panels";
                case "pipedGas" -> "piped gas";
                case "gasBottles" -> "gas bottles";
                case "wood" -> "firewood or charcoal";
                case "pellets" -> "pellets";
                case "district" -> "district heating";
                case "stove" -> "boiled on the stove";
                case "solarWater" -> "a solar water heater";
                case "heatPump" -> "a heat pump";
                case "byHand" -> "by hand";
                default -> v.asText();
            }));
            String name = switch (use) {
                case "appliances" -> "lights and appliances";
                case "hotWater" -> "hot water";
                case "car" -> "electric car";
                case "pool" -> "pool";
                case "pumping" -> "water pump";
                default -> use;
            };
            rows.add(name + ": " + String.join(", ", by));
        }
        return rows.isEmpty() ? null : capitalise(String.join("; ", rows));
    }

    private String cuts() {
        String often = switch (text("cuts")) {
            case "never" -> "Never";
            case "hardlyEver" -> "Hardly ever (once or twice a year)";
            case "monthly" -> "A few times a month";
            case "mostDays" -> "Most days";
            default -> null;
        };
        if (often == null) return null;
        StringBuilder b = new StringBuilder(often);
        if (!"never".equals(text("cuts"))) {
            String length = switch (text("cutLength")) {
                case "underHour" -> "under an hour";
                case "hours" -> "a few hours";
                case "overDay" -> "more than a day";
                default -> null;
            };
            if (length != null) b.append(", usually ").append(length);
        }
        JsonNode independent = a.get("independent");
        if (a.path("independentUnsure").asBoolean(false)) {
            b.append("; not sure about full independence from the grid (planned as staying on it)");
        } else if (independent != null && independent.isBoolean()) {
            b.append(independent.asBoolean() ? "; full independence from the grid wanted"
                    : "; full independence from the grid not wanted");
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ the place

    private String spaces() {
        Set<String> spaces = texts("spaces");
        if (spaces.contains("nowhere")) return "Nowhere";
        boolean notSure = spaces.contains("notSure");
        List<String> parts = new ArrayList<>();
        if (!"flat".equals(a.path("type").asText()) && (spaces.contains("roof") || notSure)) parts.add(roof());
        if (spaces.contains("garden") || notSure) parts.add(ground("garden", "Garden or yard"));
        if (spaces.contains("land")) parts.add(ground("land", "Open land"));
        if (spaces.contains("balcony")) parts.add(balcony());
        parts.removeIf(p -> p == null);
        String list = String.join(" · ", parts);
        return notSure ? "Not sure, to be checked on the map" + (list.isEmpty() ? "" : "; your rough guess: " + list) : list;
    }

    private JsonNode size(String space) {
        JsonNode sizes = a.get("sizes");
        return sizes == null ? null : sizes.get(space);
    }

    private Double exactM2(String space) {
        JsonNode s = size(space);
        JsonNode m2 = s == null ? null : s.get("m2");
        return m2 != null && m2.isNumber() && m2.asDouble() > 0 ? m2.asDouble() : null;
    }

    private String sizeName(String space) {
        JsonNode s = size(space);
        JsonNode v = s == null ? null : s.get("size");
        return v != null && v.isTextual() ? v.asText() : "";
    }

    private String roof() {
        // Drawn in the 3D step: as drawn (Gál Timea, 2026-12-03); the sizes and the compass were not asked.
        com.weshape.backend.calc.RoofPlanes.Roof drawn = DrawnRoof.of(a);
        if (drawn != null && drawn.totalM2() > 0) {
            String shape = switch (drawn.shape()) {
                case "flat" -> "flat";
                case "hip" -> "hipped";
                case "gambrel" -> "gambrel";
                case "dutchGable" -> "Dutch gable";
                default -> "gabled";
            };
            return "Roof as drawn: " + shape + (drawn.shape().equals("flat") || drawn.shape().equals("gambrel") ? "" : ", " + Math.round(drawn.pitchDeg()) + "°")
                    + ", about " + f.area(drawn.footprintM2()) + " of plan";
        }
        Double m2 = exactM2("roof");
        String size = m2 != null ? "about " + f.area(m2) : switch (sizeName("roof")) {
            case "small" -> "small, about " + f.area(30);
            case "medium" -> "medium, about " + f.area(60);
            case "large" -> "large, about " + f.area(100);
            default -> null;
        };
        String facing = switch (text("facing")) {
            case "south" -> "facing south";
            case "eastWest" -> "facing east–west";
            case "north" -> "facing north";
            case "flat" -> "flat roof";
            default -> null;
        };
        List<String> parts = new ArrayList<>();
        if (size != null) parts.add(size);
        if (facing != null) parts.add(facing);
        return parts.isEmpty() ? "Roof" : "Roof " + String.join(", ", parts);
    }

    private String ground(String space, String name) {
        Double m2 = exactM2(space);
        // A house's garden from its plot: how much of it the person said is free (Gál Timea, 2026-12-03).
        if (space.equals("garden") && m2 != null) {
            switch (text("gardenFree")) {
                case "all" -> {
                    return name + " about " + f.area(m2) + " (the plot less the house), all of it free";
                }
                case "part" -> {
                    return name + ": about " + f.area(m2) + " free, drawn on the plot";
                }
                default -> {
                }
            }
        }
        if (m2 != null) return name + " about " + f.area(m2);
        return switch (sizeName(space)) {
            case "small" -> name + " small, like a garage roof (about " + f.area(20) + ")";
            case "medium" -> name + " medium, like a whole house roof";
            case "large" -> name + " large, like a field";
            case "none" -> "no garden or yard";
            default -> name;
        };
    }

    private String balcony() {
        return switch (sizeName("balcony")) {
            case "small" -> "Balcony or wall small (" + f.lengths(1, 2) + " wide)";
            case "large" -> "Balcony or wall large (" + f.roundLength(3) + " or more)";
            default -> "Balcony or wall";
        };
    }

    private static final Map<String, String> ZONES = Map.ofEntries(
            Map.entry("flatWall", "Walls of the flat"),
            Map.entry("flatBalcony", "The balcony"),
            Map.entry("roofFront", "Front of the roof"),
            Map.entry("roofBack", "Back of the roof"),
            Map.entry("roofLeft", "Left side of the roof"),
            Map.entry("roofRight", "Right side of the roof"),
            Map.entry("roofWhole", "The whole roof"),
            Map.entry("frontYard", "Front yard"),
            Map.entry("backYard", "Back yard"),
            Map.entry("sideLeft", "Left of the house"),
            Map.entry("sideRight", "Right of the house"));

    /** The parts to keep free and why, then those not there at all. */
    private String keptFree() {
        JsonNode exclude = a.get("excludeSomewhere");
        if (exclude == null || !exclude.isBoolean()) return null;
        if (!exclude.asBoolean()) return "Nothing: anywhere is fine";
        List<String> parts = new ArrayList<>();
        JsonNode keeps = a.get("keeps");
        for (String z : texts("zones")) {
            String zone = ZONES.get(z);
            if (zone == null) continue;
            JsonNode keep = keeps == null ? null : keeps.get(z);
            List<String> whys = new ArrayList<>();
            if (keep != null) {
                for (String w : texts(keep, "whys")) {
                    String why = switch (w) {
                        case "chimney" -> "there is a chimney";
                        case "window" -> window(keep);
                        case "notWanted" -> "you don’t want anything there";
                        case "hardToReach" -> "hard to reach for upkeep";
                        case "rules" -> "rules don’t allow it (e.g. protected building)";
                        case "panels" -> panels(keep);
                        default -> null;
                    };
                    if (why != null) whys.add(why);
                }
            }
            parts.add(whys.isEmpty() ? zone : zone + ": " + String.join(", ", whys));
        }
        List<String> missing = new ArrayList<>();
        for (String z : texts("missing")) if (ZONES.containsKey(z)) missing.add(ZONES.get(z).toLowerCase());
        if (!missing.isEmpty()) parts.add("Not there: " + String.join(", ", missing));
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    private String panels(JsonNode keep) {
        JsonNode w = keep.get("panelsW");
        JsonNode h = keep.get("panelsH");
        if (w == null || h == null || !w.isNumber() || !h.isNumber()) return "solar panels already there";
        return "solar panels already there, " + f.widthByHeight(w.asDouble(), h.asDouble());
    }

    private String window(JsonNode keep) {
        JsonNode w = keep.get("windowW");
        JsonNode h = keep.get("windowH");
        if (w == null || h == null || !w.isNumber() || !h.isNumber()) return "there is a window";
        return "there is a window, " + f.widthByHeight(w.asDouble(), h.asDouble());
    }

    private String ownership() {
        return switch (text("ownership")) {
            case "own" -> "Owned";
            case "building" -> "Being built or bought";
            case "rent" -> "Rented";
            case "shared" -> "Shared with others (e.g. a block of flats)";
            default -> null;
        };
    }

    private String priority() {
        return switch (text("priority")) {
            case "upfront" -> "Lower upfront cost";
            case "running" -> "Lower running costs";
            case "environment" -> "Lower environmental impact";
            case "reliable" -> "Reliable supply";
            case "balanced" -> "Balanced: a bit of everything";
            default -> null;
        };
    }

    // ------------------------------------------------------------------ reading the answers

    private String text(String field) {
        JsonNode n = a.get(field);
        return n != null && n.isTextual() ? n.asText() : "";
    }

    private double num(String field) {
        JsonNode n = a.get(field);
        return n != null && n.isNumber() ? n.asDouble() : 0;
    }

    private Set<String> texts(String field) {
        return texts(a, field);
    }

    private static Set<String> texts(JsonNode node, String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = node.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }

    private static String capitalise(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
