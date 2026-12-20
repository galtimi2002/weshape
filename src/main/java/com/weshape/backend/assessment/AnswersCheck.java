package com.weshape.backend.assessment;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.report.DrawnRoof;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks a finished assessment before it is saved (agreed with Gál Timea, 2026-11-21).
 *
 * <p>The rules are the app's own: a page lets the person go on only when it is answered, and pages
 * are shown or left out by earlier answers (lib/features/assessment/assessment_flow.dart, `_steps`
 * and each page's `canContinue`). The same rules are checked here, so a report is never made from a
 * half-answered assessment. As the app already holds people back, a failure here means a fault in
 * the app (or an old app version), not a person's mistake.
 *
 * <p>Numbers must be finite and not negative, and below a bound no home reaches; the bounds are
 * there to catch nonsense, not to judge a household. Some answers are let through and flagged,
 * e.g. less than 50 kWh of electricity a month, which the person has already been asked to confirm.
 *
 * <p>The map follow-ups (animals, the stream, wind) are asked only when the map says so, which is
 * not known here: when answered they must be complete, but they are not required.
 */
public final class AnswersCheck {

    /** A flag: less than 50 kWh of electricity a month on average (the app asked to confirm it). */
    public static final String LOW_ELECTRICITY = "LOW_ELECTRICITY";

    /** Below this a month, the app asks whether the number is right (Gál Timea, 2026-11-21). */
    static final double LOW_KWH_MONTH = 50;

    // Bounds no home reaches. Per month unless said otherwise.
    static final double MAX_KWH_MONTH = 25_000;
    static final double MAX_MONEY = 1e10; // any currency, including those with very small units
    static final double MAX_FUEL_AMOUNT = 1_000_000; // a year, in any of the fuel units
    static final double MAX_BOTTLES_MONTH = 100;
    static final double MAX_AREA_M2 = 1e8; // land, in m² (10,000 ha)

    /** The most gas a home uses in a month, by the unit on the bill (about 100 MWh). */
    private static final Map<String, Double> MAX_GAS_MONTH = Map.of(
            "m3", 10_000.0, "kwh", 100_000.0, "mj", 360_000.0, "therm", 3_500.0, "ccf", 1_000.0);

    private static final Set<String> AUDIENCE = Set.of("home", "farm", "business", "community", "village", "site");
    private static final Set<String> USE = com.weshape.backend.report.Powers.USES;
    private static final Set<String> BUILDING_TYPE = Set.of("house", "flat");
    private static final Set<String> ERA = Set.of("before1960", "from1960", "from1990", "from2010", "unknown");
    /** What the walls are built of (Gál Timea, 2026-12-05); "stoneAdobe" was the stone and earth answer before. */
    private static final Set<String> MATERIAL = Set.of("brick", "aerated", "concreteBlock", "concrete", "stone", "earth", "wood",
            "metal", "plant", "mixed", "unknown", "stoneAdobe");
    private static final Set<String> RENOVATION = Set.of("walls", "roof", "windows", "heating", "none", "unknown");
    private static final Set<String> RENOVATION_AGE = Set.of("recent", "middle", "old");
    private static final Set<String> COOK_OFTEN = Set.of("rarely", "once", "more");
    private static final Set<String> INSULATION = Set.of("none", "thin", "medium", "thick", "unknown");
    private static final Set<String> FLOOR_INSULATION = Set.of("none", "insulated", "unknown");
    private static final Set<String> WINDOWS = Set.of("single", "doubleOld", "doubleNew", "triple", "mix", "unknown");
    private static final Set<String> SOURCE = Set.of("mains", "pipedGas", "district", "gasBottles", "wood", "pellets", "generator", "nothing");
    private static final Set<String> GAS_UNIT = MAX_GAS_MONTH.keySet();
    private static final Set<String> BOTTLE_UNIT = Set.of("litre", "kg", "gallon", "lb");
    private static final Set<String> EXTRA_HEAT = Set.of("now", "want", "no");
    private static final Set<String> FUEL_PRICE_UNIT = Set.of("litre", "gallon");
    /** What the generator runs on (KAN-216, Gál Timea, 2026-12-19). */
    private static final Set<String> GENERATOR_FUEL_TYPE = Set.of("diesel", "petrol", "unknown");
    private static final Set<String> BOTTLE_LITRES = Set.of("bottle", "gas");
    private static final Set<String> WOOD_UNIT = Set.of("stacked", "loose", "solid", "quintal", "tonne", "cord");
    private static final Set<String> WOOD_KIND = Set.of("hardwood", "softwood", "mixed", "unknown");
    private static final Set<String> PELLET_UNIT = Set.of("bag", "kg", "tonne", "shortTon");
    private static final Set<String> DISTRICT_UNIT = Set.of("kwh", "mwh", "gj", "gcal");
    private static final Set<String> SPACE = Set.of("roof", "garden", "land", "balcony", "notSure", "nowhere");
    private static final Set<String> AREA_SIZE = Set.of("small", "medium", "large", "none");
    private static final Set<String> FACING = Set.of("south", "eastWest", "north", "flat");
    private static final Set<String> OWNERSHIP = Set.of("own", "building", "rent", "shared");
    private static final Set<String> PRIORITY = Set.of("upfront", "running", "environment", "reliable", "balanced");
    private static final Set<String> ANIMALS = Set.of("few", "foodWaste", "crops", "none");
    private static final Set<String> ANIMAL_KIND = Set.of("cattle", "pigs", "poultry", "horses", "sheepGoats");
    private static final Set<String> CROP_KIND = Set.of("maize", "wheatBarley", "sunflower", "rapeseed", "vineyardOrchard");
    private static final Set<String> MASS_UNIT = Set.of("kg", "lb");
    private static final Set<String> AREA_UNIT = Set.of("m2", "sqft", "hectare", "acre", "are", "sotka", "negyszogol", "hold", "mu", "pyeong", "tsubo");
    private static final Set<String> CUTS = Set.of("never", "hardlyEver", "monthly", "mostDays");
    private static final Set<String> CUT_LENGTH = Set.of("underHour", "hours", "overDay");
    private static final Set<String> RIVER = Set.of("through", "others", "cannot", "notSure");
    private static final Set<String> WIND = Set.of("open", "some", "lots");
    private static final Set<String> ZONE = Set.of("roofFront", "roofBack", "roofLeft", "roofRight", "roofWhole", "frontYard", "backYard", "sideLeft", "sideRight",
            "flatWall", "flatBalcony");
    /** A flat keeps free only its own walls and balcony: its block's roof is not counted (Gál Timea, 2026-12-05). */
    private static final List<String> FLAT_ZONES = List.of("flatWall", "flatBalcony");
    private static final int MAX_PLOT_CORNERS = 60;
    private static final Set<String> ROOF_PITCH = Set.of("low", "medium", "steep");
    private static final Set<String> YARD_SHARE = Set.of("none", "shared", "own");
    private static final Set<String> ROOF_THING = Set.of("chimney", "skylight", "dormer", "other");
    /**
     * A bound on what one roof can carry: the app allows 5 chimneys and as many other things
     * as there is room for on the roof (a large house roof takes a few dozen); 6 balconies.
     */
    private static final int MAX_ROOF_THINGS = 100;
    private static final int MAX_BALCONIES = 6;
    private static final Set<String> ROOF_SHAPE = Set.of("gable", "hip", "gambrel", "dutchGable", "flat");
    private static final Set<String> KEEP_WHY = Set.of("chimney", "window", "notWanted", "hardToReach", "rules", "panels");
    // "trees": the one thing the app asked before several could be marked (2026-11-29).
    private static final Set<String> NEW_KIND = Set.of("building", "pool", "tree", "trees", "other", "treeRow");
    private static final Set<String> NEW_USE = Set.of("yes", "no", "unsure");
    private static final Set<String> TREE_HEIGHT = Set.of("low", "medium", "tall", "veryTall");
    /** A building's height, m: a garden shed up to a tower. */
    private static final double MAX_HEIGHT_M = 500;
    /** Where a building's height came from: the map data, our estimate, or the person. */
    private static final Set<String> HEIGHT_FROM = Set.of("map", "typical", "person", "satellite");

    private static final List<String> GROUND_ZONES = List.of("frontYard", "backYard", "sideLeft", "sideRight");
    private static final Map<String, List<String>> ROOF_ZONES = Map.of(
            "gable", List.of("roofFront", "roofBack"),
            "hip", List.of("roofFront", "roofBack", "roofLeft", "roofRight"),
            "gambrel", List.of("roofFront", "roofBack"),
            "dutchGable", List.of("roofFront", "roofBack", "roofLeft", "roofRight"),
            "flat", List.of("roofWhole"));

    /** What the check found: the faults (field → why), and what it let through but noticed. */
    public record Result(Map<String, String> errors, List<String> flags) {
        public boolean ok() {
            return errors.isEmpty();
        }
    }

    private final JsonNode a;
    private final UnitSystem units;
    private final Map<String, String> errors = new LinkedHashMap<>();
    private final List<String> flags = new ArrayList<>();

    private AnswersCheck(JsonNode answers, UnitSystem units) {
        this.a = answers;
        this.units = units;
    }

    public static Result check(JsonNode answers, UnitSystem units) {
        AnswersCheck c = new AnswersCheck(answers, units);
        if (answers == null || !answers.isObject()) {
            c.errors.put("answers", "missing");
        } else {
            c.run();
        }
        return new Result(Map.copyOf(c.errors), List.copyOf(c.flags));
    }

    // ------------------------------------------------------------------ the pages, in order

    private void run() {
        String unitSystem = text("unitSystem");
        if (unitSystem != null && !unitSystem.equalsIgnoreCase(units.name())) {
            error("unitSystem", "does not match the units the report is made in");
        }
        one("audience", AUDIENCE, true);
        place();
        Set<String> uses = set("uses", USE, true);
        Set<String> spaces = set("spaces", SPACE, true);
        boolean heating = uses.contains("heating");
        boolean hotWater = uses.contains("hotWater");
        // The number of people: for hot water and for cooking (KAN-341, Gál Timea, 2026-12-15).
        boolean asksPeople = hotWater || uses.contains("cooking");
        boolean roofInPlay = spaces.contains("roof") || spaces.contains("notSure");

        // The building's pages: for heating, and for the roof's load when the roof may be used.
        String type = null;
        if (heating || roofInPlay) type = building(asksPeople);
        if (heating) {
            one("wallInsulation", INSULATION, true);
            one("roofInsulation", INSULATION, true);
            // No basement (said on the building step): its insulation is not asked (Gál Timea, 2026-12-05).
            boolean noCellar = a.path("cellar").isBoolean() && !a.path("cellar").asBoolean();
            one("floorInsulation", FLOOR_INSULATION, !noCellar);
            one("windows", WINDOWS, true);
        }
        if (asksPeople && !(heating || roofInPlay)) number("people", 1, 30, true);
        // How often they cook: asked for every cooking (KAN-340, Gál Timea, 2026-12-20); answers from before have none.
        if (uses.contains("cooking")) one("cookOften", COOK_OFTEN, false);

        powers();
        Set<String> sources = set("sources", SOURCE, true);
        if (sources.contains("mains")) {
            cuts();
            electricity();
            paid();
        }
        if (sources.contains("pipedGas")) gas();
        fuels(sources);

        if (!spaces.isEmpty()) sizes(spaces, type);
        one("ownership", OWNERSHIP, true);
        one("priority", PRIORITY, true);
        followUps();
        exclude(spaces, type);
        newThing();
        around();
        plot();
        home();
    }

    private void place() {
        JsonNode p = a.get("place");
        if (p == null || !p.isObject()) {
            error("place", "missing");
            return;
        }
        coordinate(p.get("lat"), "place.lat", 90);
        coordinate(p.get("lon"), "place.lon", 180);
    }

    /** Type, size, floors and people; age, material and renovations. Returns the type. */
    private String building(boolean asksPeople) {
        String type = one("type", BUILDING_TYPE, true);
        number("area", 10, 2_000, true);
        if ("house".equals(type)) number("floors", 1, 3, true);
        // From the survey of the plot or flat (Gál Timea, 2026-12-04): the area to heat with green energy,
        // and how the basement and the attic are heated; answers from before have none.
        number("areaWanted", 10, 4_000, false);
        one("cellarHeat", EXTRA_HEAT, false);
        one("atticHeat", EXTRA_HEAT, false);
        number("atticM2", 1, 2_000, false);
        // The drawn home's parts, for the basement and attic in the heating (KAN-215, Gál Timea, 2026-12-19).
        number("livingM2", 1, 4_000, false);
        number("cellarM2", 1, 2_000, false);
        number("atticAreaM2", 0, 2_000, false);
        if (asksPeople) number("people", 1, 30, true);
        String era = one("era", ERA, true);
        one("material", MATERIAL, true);
        boolean old = "before1960".equals(era) || "from1960".equals(era) || "unknown".equals(era);
        if (old) {
            Set<String> renovations = set("renovations", RENOVATION, true);
            JsonNode ages = a.get("renovationAge");
            for (String r : renovations) {
                if (r.equals("none") || r.equals("unknown")) continue;
                JsonNode age = ages == null ? null : ages.get(r);
                if (age == null || !age.isTextual() || !RENOVATION_AGE.contains(age.asText())) {
                    error("renovationAge." + r, "missing");
                }
            }
        }
        return type;
    }

    private void cuts() {
        String cuts = one("cuts", CUTS, true);
        String length = one("cutLength", CUT_LENGTH, cuts != null && !cuts.equals("never"));
        boolean offGridPossible = !("mostDays".equals(cuts) && ("hours".equals(length) || "overDay".equals(length)));
        boolean asked = cuts != null && (cuts.equals("never") || length != null) && offGridPossible;
        // "I don't know" is a neutral answer: then "independent" is not given (Gál Timea, 2026-12-04).
        Boolean unsure = bool("independentUnsure", false);
        if (asked) bool("independent", !Boolean.TRUE.equals(unsure));
    }

    private void electricity() {
        double perMonth;
        if (bool("useYear", false) == Boolean.TRUE) {
            Double year = number("electricityYearKwh", 0, MAX_KWH_MONTH * 12, true);
            perMonth = year == null ? Double.NaN : year / 12;
        } else if (bool("useAverage", false) == Boolean.TRUE) {
            Double avg = number("electricityAverageKwh", 0, MAX_KWH_MONTH, true);
            perMonth = avg == null ? Double.NaN : avg;
        } else {
            months();
            List<Double> three = three("electricityKwh", 0, MAX_KWH_MONTH);
            perMonth = three.contains(null) ? Double.NaN : (three.get(0) + three.get(1) + three.get(2)) / 3;
        }
        if (perMonth < LOW_KWH_MONTH) flags.add(LOW_ELECTRICITY);
    }

    private void months() {
        JsonNode m = a.get("months");
        if (m == null || m.isNull()) return; // the app's default: January to March
        if (!m.isArray() || m.size() != 3) {
            error("months", "three months");
            return;
        }
        for (int i = 0; i < 3; i++) {
            JsonNode v = m.get(i);
            if (!v.isIntegralNumber() || v.asInt() < 0 || v.asInt() > 11) error("months[" + i + "]", "a month from 0 to 11");
        }
    }

    private void paid() {
        if (bool("useYear", false) == Boolean.TRUE) {
            number("paidYear", 0, MAX_MONEY, true);
        } else if (bool("useAverage", false) == Boolean.TRUE) {
            number("paidAverage", 0, MAX_MONEY, true);
        } else {
            three("paid", 0, MAX_MONEY);
        }
    }

    private void gas() {
        String unit = text("gasUnit");
        if (unit == null) unit = "m3"; // the app's default
        if (!GAS_UNIT.contains(unit)) {
            error("gasUnit", "unknown value");
            return;
        }
        double max = MAX_GAS_MONTH.get(unit);
        if (bool("gasUseYear", false) == Boolean.TRUE) {
            number("gasYearAmount", 0, max * 12, true);
            number("gasYearPaid", 0, MAX_MONEY, true);
        } else {
            three("gasAmount", 0, max);
            three("gasPaid", 0, MAX_MONEY);
        }
    }

    /** District heat, firewood, pellets, bottled gas: the fuels page. */
    private void fuels(Set<String> sources) {
        if (sources.contains("district")) {
            number("districtPerMonth", 0, MAX_MONEY, true);
            bool("districtWholeYear", true); // or only in the heating season
            if (bool("districtNotOnBill", false) != Boolean.TRUE) {
                number("districtHeatAmount", 0, MAX_FUEL_AMOUNT, true);
                one("districtUnit", DISTRICT_UNIT, false);
            }
        }
        if (sources.contains("wood")) {
            Double amount = number("firewoodAmount", 0, MAX_FUEL_AMOUNT, true);
            one("firewoodUnit", WOOD_UNIT, false);
            if (amount != null && amount > 0) {
                one("firewoodKind", WOOD_KIND, true);
                number("firewoodPrice", 0, MAX_MONEY, true);
            }
        }
        if (sources.contains("pellets")) {
            Double amount = number("pelletsAmount", 0, MAX_FUEL_AMOUNT, true);
            one("pelletsUnit", PELLET_UNIT, false);
            number("pelletBagKg", 1, 100, false);
            if (amount != null && amount > 0) number("pelletsPrice", 0, MAX_MONEY, true);
        }
        // The generator's fuel a month (Gál Timea, 2026-12-04); answers from before it have none.
        if (sources.contains("generator")) {
            number("generatorFuelPerMonth", 0, MAX_MONEY, false);
            // And what a litre or a US gallon of it costs (Gál Timea, 2026-12-04).
            number("generatorFuelPrice", 0, MAX_MONEY, false);
            one("generatorFuelPriceUnit", FUEL_PRICE_UNIT, false);
            // Diesel, petrol or not known (KAN-216, 2026-12-19); the app asks it, older answers have none.
            one("generatorFuelType", GENERATOR_FUEL_TYPE, false);
        }
        if (sources.contains("gasBottles")) {
            // A winter month and a summer month (decided with Gál Timea, 2026-11-21).
            number("gasBottlesWinter", 0, MAX_BOTTLES_MONTH, true);
            number("gasBottlesSummer", 0, MAX_BOTTLES_MONTH, true);
            number("bottleSize", 0.1, 1_000, true);
            number("bottlePrice", 0, MAX_MONEY, true);
            String unit = one("bottleUnit", BOTTLE_UNIT, false);
            if (unit == null) unit = units == UnitSystem.US ? "lb" : "kg"; // the app's default
            if (unit.equals("litre")) one("bottleLitres", BOTTLE_LITRES, true);
        }
    }

    /** Every place shown needs a size (a choice or the exact area), and the roof and the balcony their facing. */
    private void sizes(Set<String> spaces, String type) {
        boolean notSure = spaces.contains("notSure");
        List<String> shown = new ArrayList<>();
        // A flat: its block's roof is neither counted nor asked (Gál Timea, 2026-12-05).
        if (!"flat".equals(type) && (spaces.contains("roof") || notSure)) shown.add("roof");
        if (spaces.contains("garden") || notSure) shown.add("garden");
        if (spaces.contains("land")) shown.add("land");
        // A balcony drawn on the building gives its own length and the way it faces: neither is asked
        // then (Gál Timea, 2026-12-04; the app no longer asks them, 2026-12-05).
        JsonNode drawnBalconies = a.get("balconies");
        boolean balconyDrawn = drawnBalconies != null && drawnBalconies.isArray() && !drawnBalconies.isEmpty();
        if (spaces.contains("balcony") && !balconyDrawn) shown.add("balcony");
        // A roof drawn in the 3D step gives its own size and the way it faces: neither is asked
        // then (Gál Timea, 2026-12-03).
        boolean drawn = shown.contains("roof") && DrawnRoof.of(a) != null;
        if (drawn) shown.remove("roof");
        JsonNode sizes = a.get("sizes");
        for (String s : shown) {
            JsonNode one = sizes == null ? null : sizes.get(s);
            String size = one == null ? null : textOf(one.get("size"));
            JsonNode m2 = one == null ? null : one.get("m2");
            boolean hasSize = size != null && AREA_SIZE.contains(size);
            boolean hasArea = m2 != null && m2.isNumber() && m2.asDouble() > 0 && m2.asDouble() <= MAX_AREA_M2;
            if (size != null && !AREA_SIZE.contains(size)) error("sizes." + s + ".size", "unknown value");
            if (!hasSize && !hasArea) error("sizes." + s, "missing");
        }
        if (shown.contains("roof")) one("facing", FACING, true);
        else if (drawn && a.hasNonNull("facing")) one("facing", FACING, false);
        // The balcony's own direction (asked from 2026-11-22: its panels hang almost upright).
        if (shown.contains("balcony")) one("balconyFacing", FACING, true);
    }

    /** The map's questions: complete when answered, not required (the map decides whether they are asked). */
    private void followUps() {
        Set<String> animals = set("animals", ANIMALS, false);
        if (animals.contains("few")) {
            JsonNode counts = a.get("animalCounts");
            boolean any = false;
            if (counts != null && counts.isObject()) {
                for (var e : iterable(counts)) {
                    if (!ANIMAL_KIND.contains(e.getKey())) error("animalCounts." + e.getKey(), "unknown value");
                    JsonNode n = e.getValue();
                    if (!n.isNumber() || n.asDouble() < 0 || n.asDouble() > 100_000) error("animalCounts." + e.getKey(), "a number from 0 to 100000");
                    else if (n.asDouble() > 0) any = true;
                }
            }
            if (!any) error("animalCounts", "missing");
        }
        if (animals.contains("foodWaste")) {
            number("foodWastePerWeek", 0, 10_000, true);
            one("foodWasteUnit", MASS_UNIT, true);
        }
        if (animals.contains("crops")) {
            JsonNode crops = a.get("cropArea");
            if (crops == null || !crops.isObject() || crops.isEmpty()) {
                error("cropArea", "missing");
            } else {
                for (var e : iterable(crops)) {
                    if (!CROP_KIND.contains(e.getKey())) error("cropArea." + e.getKey(), "unknown value");
                    JsonNode n = e.getValue();
                    if (n == null || !n.isNumber() || n.asDouble() < 0 || n.asDouble() > MAX_AREA_M2) error("cropArea." + e.getKey(), "missing");
                }
            }
            one("cropUnit", AREA_UNIT, true);
        }
        one("river", RIVER, false);
        one("wind", WIND, false);
    }

    /** "Is there anywhere nothing should go?": with "yes", why for each part kept free. */
    private void exclude(Set<String> spaces, String type) {
        Boolean somewhere = bool("excludeSomewhere", true);
        if (somewhere != Boolean.TRUE) return;
        String shape = one("roofShape", ROOF_SHAPE, false);
        if (shape == null) shape = "gable"; // the app's default drawing
        Set<String> zones = set("zones", ZONE, false);
        set("missing", ZONE, false);
        List<String> available = "flat".equals(type) ? new ArrayList<>(FLAT_ZONES) : new ArrayList<>(ROOF_ZONES.get(shape));
        if (hasYard(spaces, type)) available.addAll(GROUND_ZONES);
        JsonNode keeps = a.get("keeps");
        for (String z : available) {
            if (!zones.contains(z)) continue;
            JsonNode k = keeps == null ? null : keeps.get(z);
            if (k == null || !k.isObject()) {
                error("keeps." + z, "missing");
                continue;
            }
            Set<String> whys = setOf(k.get("whys"), "keeps." + z + ".whys", KEEP_WHY, true);
            if (whys.contains("window")) {
                positive(k.get("windowW"), "keeps." + z + ".windowW", 100);
                positive(k.get("windowH"), "keeps." + z + ".windowH", 100);
            }
            // Solar panels already on that side of the roof, and how much of it they take (Gál Timea, 2026-12-05).
            if (whys.contains("panels")) {
                positive(k.get("panelsW"), "keeps." + z + ".panelsW", 100);
                positive(k.get("panelsH"), "keeps." + z + ".panelsH", 100);
            }
        }
    }

    private boolean hasYard(Set<String> spaces, String type) {
        if ("flat".equals(type)) return false;
        if (spaces.contains("land")) return true;
        if (!spaces.contains("garden") && !spaces.contains("notSure")) return false;
        JsonNode garden = a.path("sizes").path("garden").get("size");
        return garden == null || !"none".equals(garden.asText());
    }

    /**
     * What the map does not show: one or more things (Gál Timea, 2026-11-29), each with where, what,
     * and how big or tall; an app from before sends one, in the answers themselves.
     */
    private void newThing() {
        if (bool("newThing", true) != Boolean.TRUE) return;
        JsonNode things = a.get("things");
        if (things == null || things.isNull()) {
            thing(a, "");
            return;
        }
        if (!things.isArray() || things.isEmpty()) {
            error("things", "missing");
            return;
        }
        for (int i = 0; i < things.size(); i++) thing(things.get(i), "things[" + i + "].");
    }

    private void thing(JsonNode t, String at) {
        if (t == null || !t.isObject()) {
            error(at.isEmpty() ? "things" : at.substring(0, at.length() - 1), "not an object");
            return;
        }
        numberOf(t.get("newLat"), at + "newLat", -90, 90, true);
        numberOf(t.get("newLon"), at + "newLon", -180, 180, true);
        String kind = oneOf(t, at, "newKind", NEW_KIND, true);
        if ("building".equals(kind) || "other".equals(kind)) oneOf(t, at, "newUsable", NEW_USE, true);
        if ("building".equals(kind) && !at.isEmpty()) positive(t.get("newHeightM"), at + "newHeightM", MAX_HEIGHT_M);
        if ("trees".equals(kind) || "tree".equals(kind) || "treeRow".equals(kind)) {
            oneOf(t, at, "newTreeHeight", TREE_HEIGHT, true);
        } else if (kind != null) {
            String size = oneOf(t, at, "newSize", AREA_SIZE, false);
            JsonNode m2 = t.get("newAreaM2");
            boolean hasArea = m2 != null && m2.isNumber() && m2.asDouble() > 0 && m2.asDouble() <= MAX_AREA_M2;
            if (size == null && !hasArea) error(at + "newSize", "missing");
        }
    }

    /**
     * The buildings at the place and within 50 m (Gál Timea, 2026-11-29), each with its height:
     * kept for the shade they cast. Optional: an app from before sends none.
     */
    private void around() {
        JsonNode list = a.get("around");
        if (list == null || list.isNull()) return;
        if (!list.isArray()) {
            error("around", "a list");
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            JsonNode b = list.get(i);
            String at = "around[" + i + "].";
            if (b == null || !b.isObject()) {
                error("around[" + i + "]", "not an object");
                continue;
            }
            if (textOf(b.get("id")) == null) error(at + "id", "missing");
            positive(b.get("heightM"), at + "heightM", MAX_HEIGHT_M);
            // Levels the person counted (rows of windows), when given.
            numberOf(b.get("floors"), at + "floors", 1, 200, false);
            oneOf(b, at, "from", HEIGHT_FROM, true);
            // Pulled down or cut since the map was made: it shades nothing (Gál Timea, 2026-11-30).
            JsonNode gone = b.get("gone");
            if (gone != null && !gone.isNull() && !gone.isBoolean()) error(at + "gone", "true or false");
        }
    }

    /**
     * The person's plot round their building (Gál Timea, 2026-11-29): its corners [lat, lon], our
     * estimate or moved by them. Optional: none without a building, or with "no plot of my own".
     */
    private void plot() {
        JsonNode none = a.get("noPlot");
        if (none != null && !none.isNull() && !none.isBoolean()) error("noPlot", "true or false");
        JsonNode list = a.get("plot");
        if (list == null || list.isNull()) return;
        if (!list.isArray() || list.size() < 3 || list.size() > MAX_PLOT_CORNERS) {
            error("plot", "a list of 3 to " + MAX_PLOT_CORNERS + " corners");
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            JsonNode c = list.get(i);
            if (c == null || !c.isArray() || c.size() != 2) {
                error("plot[" + i + "]", "[latitude, longitude]");
                continue;
            }
            numberOf(c.get(0), "plot[" + i + "][0]", -90, 90, true);
            numberOf(c.get(1), "plot[" + i + "][1]", -180, 180, true);
        }
    }

    /**
     * The person's building in 3D (Gál Timea, 2026-11-29): the roof's pitch, what is on the roof
     * (m from the middle of the building) and the balconies (side, place along it, level,
     * width). All optional.
     */
    private void home() {
        one("roofPitch", ROOF_PITCH, false);
        // A flat in a block: where it is, and its yard or garden (shared or its own).
        JsonNode flat = a.get("flatSpot");
        if (flat != null && !flat.isNull()) {
            if (!flat.isObject()) {
                error("flatSpot", "an object");
            } else {
                numberOf(flat.get("wall"), "flatSpot.wall", 0, 1000, true);
                numberOf(flat.get("along"), "flatSpot.along", 0, 1, true);
                numberOf(flat.get("level"), "flatSpot.level", 1, 200, true);
                numberOf(flat.get("widthM"), "flatSpot.widthM", 2, 100, false);
                numberOf(flat.get("depthM"), "flatSpot.depthM", 2, 60, false);
                numberOf(flat.get("heightM"), "flatSpot.heightM", 1.5, 10, false);
                numberOf(flat.get("end"), "flatSpot.end", 0, 1, false);
                JsonNode windows = flat.get("windows");
                if (windows != null && !windows.isNull()) {
                    if (!windows.isArray() || windows.size() > 50) {
                        error("flatSpot.windows", "a list of at most 50");
                    } else {
                        // Each of their windows: where its middle is (m along that side, m above
                        // the flat's floor) and its width and height (m).
                        for (int i = 0; i < windows.size(); i++) {
                            JsonNode w = windows.get(i);
                            String at = "flatSpot.windows[" + i + "].";
                            if (w == null || !w.isObject()) {
                                error("flatSpot.windows[" + i + "]", "not an object");
                                continue;
                            }
                            numberOf(w.get("s"), at + "s", 0, 1000, true);
                            numberOf(w.get("z"), at + "z", -1, 12, true);
                            numberOf(w.get("w"), at + "w", 0.1, 20, true);
                            numberOf(w.get("h"), at + "h", 0.1, 10, true);
                            numberOf(w.get("corner"), at + "corner", 0, 1, false);
                        }
                    }
                }
            }
        }
        one("yardShare", YARD_SHARE, false);
        number("flatFloor", 0, 199, false);
        // The flat's real floor area from the contract, when it is not a rectangle (Gál Timea, 2026-12-16).
        number("flatFloorAreaM2", 5, 2_000, false);
        JsonNode areaUnknown = a.get("flatFloorAreaUnknown");
        if (areaUnknown != null && !areaUnknown.isNull() && !areaUnknown.isBoolean()) error("flatFloorAreaUnknown", "true or false");
        JsonNode yard = a.get("yard");
        if (yard != null && !yard.isNull()) {
            if (!yard.isObject()) {
                error("yard", "an object");
            } else {
                numberOf(yard.get("x"), "yard.x", -500, 500, true);
                numberOf(yard.get("y"), "yard.y", -500, 500, true);
                numberOf(yard.get("widthM"), "yard.widthM", 1, 1000, false);
                numberOf(yard.get("lengthM"), "yard.lengthM", 1, 1000, false);
            }
        }
        JsonNode things = a.get("roofThings");
        if (things != null && !things.isNull()) {
            if (!things.isArray() || things.size() > MAX_ROOF_THINGS) {
                error("roofThings", "a list of at most " + MAX_ROOF_THINGS);
            } else {
                for (int i = 0; i < things.size(); i++) {
                    JsonNode t = things.get(i);
                    String at = "roofThings[" + i + "].";
                    if (t == null || !t.isObject()) {
                        error("roofThings[" + i + "]", "not an object");
                        continue;
                    }
                    oneOf(t, at, "kind", ROOF_THING, true);
                    numberOf(t.get("x"), at + "x", -500, 500, true);
                    numberOf(t.get("y"), at + "y", -500, 500, true);
                }
            }
        }
        JsonNode balconies = a.get("balconies");
        if (balconies == null || balconies.isNull()) return;
        if (!balconies.isArray() || balconies.size() > MAX_BALCONIES) {
            error("balconies", "a list of at most " + MAX_BALCONIES);
            return;
        }
        for (int i = 0; i < balconies.size(); i++) {
            JsonNode b = balconies.get(i);
            String at = "balconies[" + i + "].";
            if (b == null || !b.isObject()) {
                error("balconies[" + i + "]", "not an object");
                continue;
            }
            numberOf(b.get("wall"), at + "wall", 0, 1000, true);
            numberOf(b.get("along"), at + "along", 0, 1, true);
            numberOf(b.get("level"), at + "level", 1, 200, true);
            numberOf(b.get("widthM"), at + "widthM", 0.5, 50, true);
        }
    }

    private String oneOf(JsonNode node, String at, String field, Set<String> allowed, boolean required) {
        JsonNode n = node.get(field);
        if (n == null || n.isNull()) {
            if (required) error(at + field, "missing");
            return null;
        }
        if (!n.isTextual() || !allowed.contains(n.asText())) {
            error(at + field, "unknown value");
            return null;
        }
        return n.asText();
    }

    // ------------------------------------------------------------------ helpers

    private void error(String field, String why) {
        errors.putIfAbsent(field, why);
    }

    private String text(String field) {
        return textOf(a.get(field));
    }

    private static String textOf(JsonNode n) {
        return n == null || n.isNull() || !n.isTextual() ? null : n.asText();
    }

    /** One value from [allowed]; null when absent (an error if [required]) or unknown (an error). */
    private String one(String field, Set<String> allowed, boolean required) {
        JsonNode n = a.get(field);
        if (n == null || n.isNull()) {
            if (required) error(field, "missing");
            return null;
        }
        if (!n.isTextual() || !allowed.contains(n.asText())) {
            error(field, "unknown value");
            return null;
        }
        return n.asText();
    }

    /** What powers each use today (optional: answers from before it have none). */
    private void powers() {
        JsonNode p = a.get("powers");
        if (p == null || p.isNull()) return;
        if (!p.isObject()) {
            error("powers", "an object");
            return;
        }
        p.fieldNames().forEachRemaining(use -> {
            if (!com.weshape.backend.report.Powers.USES.contains(use)) error("powers", "unknown use " + use);
            else setOf(p.get(use), "powers." + use, com.weshape.backend.report.Powers.POWERS, false);
        });
    }

    private Set<String> set(String field, Set<String> allowed, boolean required) {
        return setOf(a.get(field), field, allowed, required);
    }

    private Set<String> setOf(JsonNode n, String field, Set<String> allowed, boolean required) {
        Set<String> out = new LinkedHashSet<>();
        if (n == null || n.isNull() || (n.isArray() && n.isEmpty())) {
            if (required) error(field, "missing");
            return out;
        }
        if (!n.isArray()) {
            error(field, "a list");
            return out;
        }
        for (JsonNode v : n) {
            if (v.isTextual() && allowed.contains(v.asText())) out.add(v.asText());
            else error(field, "unknown value");
        }
        return out;
    }

    private Boolean bool(String field, boolean required) {
        JsonNode n = a.get(field);
        if (n == null || n.isNull()) {
            if (required) error(field, "missing");
            return null;
        }
        if (!n.isBoolean()) {
            error(field, "true or false");
            return null;
        }
        return n.asBoolean();
    }

    private Double number(String field, double min, double max, boolean required) {
        return numberOf(a.get(field), field, min, max, required);
    }

    private Double numberOf(JsonNode n, String field, double min, double max, boolean required) {
        if (n == null || n.isNull()) {
            if (required) error(field, "missing");
            return null;
        }
        if (!n.isNumber() || !Double.isFinite(n.asDouble()) || n.asDouble() < min || n.asDouble() > max) {
            error(field, "a number from " + plain(min) + " to " + plain(max));
            return null;
        }
        return n.asDouble();
    }

    private void positive(JsonNode n, String field, double max) {
        if (n == null || n.isNull()) {
            error(field, "missing");
        } else if (!n.isNumber() || !(n.asDouble() > 0) || n.asDouble() > max) {
            error(field, "a number above 0, up to " + plain(max));
        }
    }

    /** Three monthly values, all given. */
    private List<Double> three(String field, double min, double max) {
        List<Double> out = new ArrayList<>(List.of(Double.NaN, Double.NaN, Double.NaN));
        JsonNode n = a.get(field);
        if (n == null || !n.isArray() || n.size() != 3) {
            error(field, "three values");
            return java.util.Arrays.asList(null, null, null);
        }
        for (int i = 0; i < 3; i++) out.set(i, numberOf(n.get(i), field + "[" + i + "]", min, max, true));
        return out;
    }

    private void coordinate(JsonNode n, String field, double limit) {
        numberOf(n, field, -limit, limit, true);
    }

    private static Iterable<Map.Entry<String, JsonNode>> iterable(JsonNode object) {
        return object::fields;
    }

    private static String plain(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1e15 ? String.valueOf((long) v) : String.valueOf(v);
    }
}
