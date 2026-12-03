package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.bio.BioPoint;
import com.weshape.backend.calc.Biogas;
import com.weshape.backend.calc.Eligibility;
import com.weshape.backend.calc.Hydro;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.SolarPv;
import com.weshape.backend.calc.Wind;
import com.weshape.backend.geo.GeoPoint;
import com.weshape.backend.hydro.HydroData;
import com.weshape.backend.hydro.HydroPoint;
import com.weshape.backend.solar.SolarPoint;
import com.weshape.backend.wind.WindPoint;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.weshape.backend.report.ReportFormat.NBSP;

/**
 * "Resource data at the address": sun, wind, water, biomass and the ground at the place, each with
 * its value, where it comes from, how far it can be trusted and what it means here. Decided with Gál Timea,
 * 2026-11-22 (docs/decisions/2026-11-22-report-resources.md):
 *
 * <ul>
 *   <li>Sun: the PVGIS yield at the best tilt facing the equator, and on the person's own roof by the
 *       expert's orientation factors ({@link SolarPv#orientationFactor}).</li>
 *   <li>Wind: the Global Wind Atlas speed at 50 m (100 m where 50 m is missing) taken to a 20 m tower
 *       in the surroundings the person described (open, many trees, suburb); the expert's limits:
 *       below 4.5 m/s ruled out, 4.5–5.5 possible, from 5.5 good ({@link Wind}).</li>
 *   <li>Water: the nearest RiverATLAS reach, whether the person can reach it, and the expert's limits:
 *       within 500 m, at least 3 m of head, 10 L/s in the dry season, 300 W ({@link Hydro}).</li>
 *   <li>Biomass: biogas from the person's own animals (at least 20 kg of manure a day), food waste and
 *       crop residue; the residues within 25 km for information.</li>
 *   <li>Ground: the temperature near the surface, for a ground-source heat pump; the temperature at
 *       depth for information only.</li>
 *   <li>Confidence: fixed per source, the reason in the notes.</li>
 * </ul>
 */
public final class Resources {

    /** The tower of a home turbine, m; the height of the expert's terrain factors [Decided with Gál Timea]. */
    public static final double TOWER_M = 20;

    /** How far the river map is searched ({@code HydroData}: 2 km). */
    static final double RIVER_SEARCH_KM = 2.0;

    public enum Kind { SOLAR, WIND, HYDRO, BIOMASS, GEOTHERMAL }

    public enum Result {
        AVAILABLE("Available"), GOOD("Good"), POSSIBLE("Possible"), RULED_OUT("Ruled out"),
        NOT_ASSESSED("Not assessed"), NO_DATA("No data");

        public final String label;

        Result(String label) {
            this.label = label;
        }
    }

    public enum Confidence { HIGH, MEDIUM, LOW }

    /** One row of the table; the texts are plain (escaped when written). */
    public record Row(Kind kind, String value, String source, Confidence confidence, Result result, String why) {
    }

    /**
     * What the maps gave for the place; a field is null when there was nothing there (for the river:
     * none within {@link #RIVER_SEARCH_KM} km), and the flag says when the data could not be read.
     */
    public record Found(SolarPoint solar, boolean solarUnavailable, WindPoint wind, boolean windUnavailable,
                        HydroPoint hydro, boolean hydroUnavailable, BioPoint bio, boolean bioUnavailable,
                        GeoPoint geo, boolean geoUnavailable, List<SolarPoint> upright, double[] diffuse) {

        public Found(SolarPoint solar, boolean solarUnavailable, WindPoint wind, boolean windUnavailable,
                     HydroPoint hydro, boolean hydroUnavailable, BioPoint bio, boolean bioUnavailable,
                     GeoPoint geo, boolean geoUnavailable) {
            this(solar, solarUnavailable, wind, windUnavailable, hydro, hydroUnavailable, bio, bioUnavailable, geo,
                    geoUnavailable, null, null);
        }

        /** With PVGIS for an upright panel on the balcony (one entry per direction). */
        public Found withUpright(List<SolarPoint> upright) {
            return new Found(solar, solarUnavailable, wind, windUnavailable, hydro, hydroUnavailable, bio, bioUnavailable,
                    geo, geoUnavailable, upright, diffuse);
        }

        /** With PVGIS's diffuse share of the light each month (Kd), for the shade. */
        public Found withDiffuse(double[] diffuse) {
            return new Found(solar, solarUnavailable, wind, windUnavailable, hydro, hydroUnavailable, bio, bioUnavailable,
                    geo, geoUnavailable, upright, diffuse);
        }
    }

    private final JsonNode a;
    private final ReportFormat f;
    private final double lat;
    private final Found found;

    private Resources(JsonNode answers, ReportFormat format, double latitude, Found found) {
        this.a = answers;
        this.f = format;
        this.lat = latitude;
        this.found = found;
    }

    public static List<Row> of(JsonNode answers, ReportFormat format, double latitude, Found found) {
        Resources r = new Resources(answers, format, latitude, found);
        return List.of(r.solar(), r.wind(), r.hydro(), r.biomass(), r.geothermal());
    }

    /** The wind at the hub of a home turbine on a {@link #TOWER_M} tower, with its verdict. */
    public record Hub(double speedMs, Wind.Verdict verdict) {
    }

    /** The wind at the hub, as in the resource table; null without wind data at the place. */
    static Hub windHub(JsonNode answers, Found found) {
        return windHub(answers, found, TOWER_M);
    }

    /** The wind at the hub of a turbine on a tower of this height; null without wind data at the place. */
    static Hub windHub(JsonNode answers, Found found, double towerM) {
        if (found == null || found.wind() == null) return null;
        WindPoint w = found.wind();
        int mapHeight = 100;
        double mapSpeed = w.speed100();
        for (WindPoint.Speed s : w.speeds()) {
            if (s.height() == 50) {
                mapHeight = 50;
                mapSpeed = s.speed();
            }
        }
        double hub = Wind.hubSpeed(mapSpeed, mapHeight, towerM, new Resources(answers, null, 0, found).terrain());
        return new Hub(hub, Wind.verdict(hub));
    }

    /**
     * The river site as the resource table shows it "possible"; null when the table rules it out or does not
     * assess it (no river, too far, cannot be reached).
     */
    static Hydro.Site hydroSite(JsonNode answers, Found found) {
        if (found == null || found.hydro() == null) return null;
        HydroPoint h = found.hydro();
        double distanceM = h.distanceKm() * 1000;
        if (distanceM > Hydro.MAX_STREAM_DISTANCE_M) return null;
        JsonNode river = answers.get("river");
        if (river != null && "cannot".equals(river.asText())) return null;
        double pipeM = Math.min(Hydro.MAX_PIPE_M, h.reachKm() * 1000);
        double headM = h.reachKm() > 0 ? h.headM() * pipeM / (h.reachKm() * 1000) : 0;
        double dryLps = h.driestMonthFlow() * (1 - h.ecologicalShare()) * 1000;
        Hydro.Site site = Hydro.assess(headM, dryLps, distanceM, pipeM);
        return site.shown() ? site : null;
    }

    // ------------------------------------------------------------------ sun

    /** The person's roof as the expert's facing; null when no roof facing was given. */
    SolarPv.Facing facing() {
        return switch (text("facing")) {
            case "south" -> SolarPv.Facing.SOUTH;
            case "eastWest" -> SolarPv.Facing.EAST_OR_WEST;
            case "north" -> SolarPv.Facing.NORTH;
            case "flat" -> SolarPv.Facing.FLAT;
            default -> null;
        };
    }

    private Row solar() {
        SolarPoint s = found.solar();
        if (s == null) {
            return new Row(Kind.SOLAR, found.solarUnavailable() ? "The solar data could not be read just now"
                    : "No solar data at this place", "PVGIS, European Commission JRC", Confidence.LOW, Result.NO_DATA, null);
        }
        String toward = lat < 0 ? "north" : "south";
        StringBuilder v = new StringBuilder();
        v.append(f.whole(s.pvout())).append(NBSP).append("kWh/kWp a year at the best tilt (")
                .append(f.whole(s.opta())).append("°, facing ").append(Math.abs(lat) < SolarPv.EQUATOR_BAND_DEG ? "any way" : toward)
                .append("); ").append(f.whole(s.gti())).append(NBSP).append("kWh/m² of sunlight a year on that plane");
        SolarPv.Facing roof = facing();
        if (roof != null) {
            Range k = SolarPv.orientationFactor(roof, lat).times(s.pvout());
            String yours = switch (text("facing")) {
                case "south" -> "facing south";
                case "eastWest" -> "facing east–west";
                case "north" -> "facing north";
                default -> "flat";
            };
            v.append(". On your roof (").append(yours).append("): ").append(range(k)).append(NBSP).append("kWh/kWp");
        }
        String why = s.example() ? "Example values: the real data was not available for this report." : null;
        return new Row(Kind.SOLAR, v.toString(), s.source(), s.example() ? Confidence.LOW : Confidence.HIGH,
                s.pvout() > 0 ? Result.AVAILABLE : Result.NO_DATA, why);
    }

    private String range(Range r) {
        String lo = f.whole(Math.round(r.low() / 10) * 10);
        String hi = f.whole(Math.round(r.high() / 10) * 10);
        return lo.equals(hi) ? "about " + lo : lo + "–" + hi;
    }

    // ------------------------------------------------------------------ wind

    /** The surroundings the person described, as the expert's terrain [Decided with Gál Timea]. */
    Wind.Terrain terrain() {
        return switch (text("wind")) {
            case "open" -> Wind.Terrain.OPEN;
            case "lots" -> Wind.Terrain.SUBURB;
            default -> Wind.Terrain.MANY_TREES; // "some", and not asked: the middle case
        };
    }

    private Row wind() {
        WindPoint w = found.wind();
        if (w == null) {
            return new Row(Kind.WIND, found.windUnavailable() ? "The wind data could not be read just now"
                    : "No wind data at this place", "Global Wind Atlas", Confidence.LOW, Result.NO_DATA, null);
        }
        int mapHeight = 100;
        double mapSpeed = w.speed100();
        for (WindPoint.Speed s : w.speeds()) {
            if (s.height() == 50) {
                mapHeight = 50;
                mapSpeed = s.speed();
            }
        }
        Wind.Terrain terrain = terrain();
        double hub = Wind.hubSpeed(mapSpeed, mapHeight, TOWER_M, terrain);
        String surroundings = switch (terrain) {
            case OPEN -> "wide open";
            case SUBURB -> "lots of trees or buildings";
            default -> text("wind").isEmpty() ? "surroundings not asked, a middle case" : "some trees or buildings";
        };
        StringBuilder v = new StringBuilder();
        v.append(f.speed(mapSpeed)).append(" at ").append(f.roundLength(mapHeight)).append(" on the map");
        if (w.powerDensity100() != null) {
            v.append(" (").append(f.whole(w.powerDensity100())).append(NBSP).append("W/m² at ").append(f.roundLength(100)).append(")");
        }
        v.append("; at a ").append(f.roundLength(TOWER_M)).append(" tower here (").append(surroundings).append("): about ")
                .append(f.speed(hub));
        Wind.Verdict verdict = Wind.verdict(hub);
        Result result = switch (verdict) {
            case GOOD -> Result.GOOD;
            case POSSIBLE -> Result.POSSIBLE;
            case TOO_LOW -> Result.RULED_OUT;
        };
        String why = switch (verdict) {
            case TOO_LOW -> "Below " + f.speed(Wind.POSSIBLE_MS) + ", too little for a small turbine";
            case POSSIBLE -> "Between " + f.speed(Wind.POSSIBLE_MS) + " and " + f.speed(Wind.GOOD_MS)
                    + ": measure the wind on site for a year first";
            case GOOD -> "From " + f.speed(Wind.GOOD_MS) + " a small turbine can work well";
        };
        return new Row(Kind.WIND, v.toString(), w.source(), Confidence.MEDIUM, result, why);
    }

    // ------------------------------------------------------------------ water

    private Row hydro() {
        HydroPoint h = found.hydro();
        String source = HydroData.SOURCE;
        if (h == null) {
            if (found.hydroUnavailable()) {
                return new Row(Kind.HYDRO, "The river data could not be read just now", source, Confidence.LOW,
                        Result.NO_DATA, null);
            }
            return new Row(Kind.HYDRO, "No river on the map within " + f.distance(RIVER_SEARCH_KM), source,
                    Confidence.MEDIUM, Result.NOT_ASSESSED, "Small streams are often missing from the map");
        }
        double distanceM = h.distanceKm() * 1000;
        // The drop a pipe of at most 300 m can catch along the reach, and the flow of the driest month
        // after the share left for nature.
        double pipeM = Math.min(Hydro.MAX_PIPE_M, h.reachKm() * 1000);
        double headM = h.reachKm() > 0 ? h.headM() * pipeM / (h.reachKm() * 1000) : 0;
        double dryLps = h.driestMonthFlow() * (1 - h.ecologicalShare()) * 1000;
        StringBuilder v = new StringBuilder();
        v.append("Nearest river reach ").append(f.distance(h.distanceKm())).append(" away; driest month ")
                .append(f.flow(h.driestMonthFlow())).append(", mean ").append(f.flow(h.meanFlow()))
                .append("; about ").append(f.length(headM)).append(" of drop along ").append(f.roundLength(pipeM));
        Hydro.Site site = Hydro.assess(headM, dryLps, distanceM, pipeM);
        String river = text("river");
        if (distanceM > Hydro.MAX_STREAM_DISTANCE_M) {
            return new Row(Kind.HYDRO, v.toString(), source, Confidence.MEDIUM, Result.NOT_ASSESSED,
                    "Further than " + f.roundLength(Hydro.MAX_STREAM_DISTANCE_M) + " from the home");
        }
        if ("cannot".equals(river)) {
            return new Row(Kind.HYDRO, v.toString(), source, Confidence.MEDIUM, Result.NOT_ASSESSED,
                    "You said you can’t reach it");
        }
        if (!site.shown()) {
            List<String> why = new ArrayList<>();
            for (Hydro.Reason r : site.reasons()) {
                why.add(switch (r) {
                    case STREAM_TOO_FAR -> "too far";
                    case PIPE_TOO_LONG -> "the pipe would be too long";
                    case HEAD_TOO_LOW -> "less than " + f.roundLength(Hydro.MIN_HEAD_M) + " of drop";
                    case FLOW_TOO_LOW -> "less than " + f.whole(Hydro.MIN_FLOW_LPS) + NBSP + "L/s in the dry season";
                    case POWER_TOO_LOW -> "under " + f.whole(Hydro.MIN_POWER_W) + NBSP + "W";
                });
            }
            return new Row(Kind.HYDRO, v.toString(), source, Confidence.MEDIUM, Result.RULED_OUT,
                    capitalise(String.join(", ", why)));
        }
        String why = "About " + f.whole(Math.round(site.powerW() / 10) * 10) + NBSP + "W all year; measure on site first"
                + ("others".equals(river) ? ". It is on someone else’s land: you need their agreement" : "")
                + ("notSure".equals(river) || river.isEmpty() ? ". Check that you can reach it" : "");
        return new Row(Kind.HYDRO, v.toString(), source, Confidence.MEDIUM, Result.POSSIBLE, why);
    }

    // ------------------------------------------------------------------ biomass

    private static final Map<String, Biogas.Animal> ANIMALS = Map.of(
            "cattle", Biogas.Animal.CATTLE, "pigs", Biogas.Animal.PIG, "poultry", Biogas.Animal.POULTRY,
            "horses", Biogas.Animal.HORSE, "sheepGoats", Biogas.Animal.SHEEP_GOAT);

    /** The person's animals and how many of each. */
    static Map<Biogas.Animal, Integer> animals(JsonNode answers) {
        Map<Biogas.Animal, Integer> animals = new EnumMap<>(Biogas.Animal.class);
        JsonNode counts = answers.get("animalCounts");
        if (counts != null && counts.isObject()) {
            counts.fields().forEachRemaining(e -> {
                Biogas.Animal animal = ANIMALS.get(e.getKey());
                if (animal != null && e.getValue().isNumber() && e.getValue().asInt() > 0) {
                    animals.put(animal, e.getValue().asInt());
                }
            });
        }
        return animals;
    }

    private Row biomass() {
        Map<Biogas.Animal, Integer> animals = animals(a);
        double manure = Biogas.manureKgPerDay(animals).typical();
        double foodWaste = num("foodWastePerWeek");
        boolean crops = a.get("cropArea") != null && a.get("cropArea").size() > 0;

        List<String> own = new ArrayList<>();
        if (!animals.isEmpty()) own.add("about " + f.mass(manure) + " of manure a day from your animals");
        if (foodWaste > 0) {
            boolean lb = "lb".equals(text("foodWasteUnit"));
            own.add(f.whole(foodWaste) + NBSP + (lb ? "lb" : "kg") + " of food waste a week");
        }
        if (crops) own.add("crop residue from your fields");
        StringBuilder v = new StringBuilder(own.isEmpty() ? "No animals, food waste or crop residue at home"
                : capitalise(String.join(", ", own)));
        BioPoint b = found.bio();
        if (b != null) {
            v.append(". Within ").append(f.distance(b.radiusKm())).append(": about ").append(f.whole(b.resourceKt() * 1000))
                    .append(NBSP).append("t of crop and forest residues a year, enough heat for about ")
                    .append(f.whole(b.homes())).append(" homes");
        }
        Result result;
        String why;
        if (Eligibility.biogasFits(manure)) {
            result = Result.POSSIBLE;
            why = "Enough manure for a small biogas digester (from " + f.mass(Eligibility.MIN_MANURE_KG_PER_DAY) + " a day)";
        } else if (!animals.isEmpty()) {
            result = Result.RULED_OUT;
            why = "Biogas needs at least " + f.mass(Eligibility.MIN_MANURE_KG_PER_DAY) + " of manure a day"
                    + " (3–5 cattle or 8–12 pigs)";
        } else {
            result = Result.RULED_OUT;
            why = "Biogas needs animals" + (foodWaste > 0 ? ": food waste alone is not enough" : "");
        }
        String source = b != null ? "Your answers; " + b.source() : "Your answers";
        return new Row(Kind.BIOMASS, v.toString(), source, Confidence.HIGH, result, why);
    }

    // ------------------------------------------------------------------ the ground

    private Row geothermal() {
        GeoPoint g = found.geo();
        if (g == null) {
            return new Row(Kind.GEOTHERMAL, found.geoUnavailable() ? "The ground data could not be read just now"
                    : "No ground data at this place", "SoilTemp; Global Heat Flow Database", Confidence.LOW,
                    Result.NO_DATA, null);
        }
        StringBuilder v = new StringBuilder("Ground near the surface about ").append(f.temperature(g.groundTemperature()))
                .append(" through the year");
        Confidence confidence = Confidence.MEDIUM;
        if (g.heatFlow() != null && !g.depths().isEmpty()) {
            GeoPoint.Depth first = g.depths().get(0);
            v.append("; ").append(f.roundLength(first.depthKm() * 1000.0)).append(" deep about ").append(f.temperature(first.temperature()))
                    .append(" (heat flow ").append(f.whole(g.heatFlow())).append(NBSP).append("mW/m²)");
        } else {
            v.append("; no heat-flow measurement near enough to estimate deeper down");
        }
        return new Row(Kind.GEOTHERMAL, v.toString(), g.source(), confidence, Result.AVAILABLE,
                "A ground-source heat pump can use it; deep geothermal is not for a single home");
    }

    // ------------------------------------------------------------------ reading

    private String text(String field) {
        JsonNode n = a.get(field);
        return n != null && n.isTextual() ? n.asText() : "";
    }

    private double num(String field) {
        JsonNode n = a.get(field);
        return n != null && n.isNumber() ? n.asDouble() : 0;
    }

    private static String capitalise(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
