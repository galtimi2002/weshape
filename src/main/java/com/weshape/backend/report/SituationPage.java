package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.DegreeDays;
import com.weshape.backend.calc.Eligibility;
import com.weshape.backend.calc.GeneratorFuel;
import com.weshape.backend.calc.Hydro;
import com.weshape.backend.calc.Wind;
import com.weshape.backend.hydro.HydroData;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.YearFromMonths;
import com.weshape.backend.climate.ClimateData;
import com.weshape.backend.report.Baseline.Energy;
import com.weshape.backend.report.Baseline.Line;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static com.weshape.backend.report.ReportFormat.NBSP;
import static com.weshape.backend.report.ReportFormat.esc;

/**
 * Page 2 of the report: "Your situation and energy today". What the person told us, what the home
 * uses and pays a year source by source (the baseline everything later is compared against), and
 * the prices the later pages count with: the person's own, ±10% for the low and high cases.
 */
public final class SituationPage {

    /** The low and high price cases around the person's own price [Judgement, WeShape]. */
    public static final double PRICE_SPREAD = 0.10;

    static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August",
            "September", "October", "November", "December"};

    private final JsonNode a;
    private final ReportFormat f;
    private final Baseline.Result baseline;
    private final double[] hdd;
    private final String country;
    private final List<Resources.Row> resources;

    /**
     * @param monthlyMeanC the place's monthly mean temperatures, January first, or null (the baseline
     *                     was then worked out without them)
     */
    public SituationPage(JsonNode answers, String country, ReportFormat format, Baseline.Result baseline,
                         double[] monthlyMeanC) {
        this(answers, country, format, baseline, monthlyMeanC, null);
    }

    /** @param resources the resource rows ({@link Resources}); null leaves that part out */
    public SituationPage(JsonNode answers, String country, ReportFormat format, Baseline.Result baseline,
                         double[] monthlyMeanC, List<Resources.Row> resources) {
        this.resources = resources;
        this.a = answers;
        this.f = format;
        this.baseline = baseline;
        this.country = country;
        this.hdd = monthlyMeanC == null ? null : DegreeDays.heating(monthlyMeanC);
    }

    /** The page's content, XHTML, to go into {@link ReportHtml#page}. */
    public String html() {
        StringBuilder b = new StringBuilder();
        b.append("<h1>Your situation and energy today</h1>");
        b.append("<p class=\"sub\">What you told us, and what your home uses and pays for energy today: the ")
                .append("baseline every option in this report is compared against.</p>");
        b.append(facts());
        if (resources != null) {
            b.append("<h2>Resource data at the address</h2>").append(resourceTable());
            b.append("<div class=\"notes\">");
            for (String n : resourceNotes()) b.append("<p class=\"small\">").append(n).append("</p>");
            b.append("</div>");
        }
        b.append("<h2>Energy baseline: what you use and pay today</h2>");
        b.append(baselineTable());
        b.append("<div class=\"notes\">");
        for (String n : notes()) b.append("<p class=\"small\">").append(n).append("</p>");
        b.append("</div>");
        String prices = priceTable();
        if (!prices.isEmpty()) {
            b.append("<h2>Price assumptions used</h2>").append(prices);
            b.append("<p class=\"small\">The central price is your own, from your bills or the prices you gave. ")
                    .append("The low and high prices (").append(f.whole(PRICE_SPREAD * 100)).append("% either way) ")
                    .append("give the best and worst cases on the later pages.</p>");
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ your situation

    private String facts() {
        List<Situation.Fact> facts = Situation.of(a, f);
        StringBuilder b = new StringBuilder("<table class=\"facts\">");
        for (int i = 0; i < facts.size(); i += 2) {
            b.append("<tr>").append(fact(facts.get(i)));
            b.append(i + 1 < facts.size() ? fact(facts.get(i + 1)) : "<td class=\"fact\"></td>");
            b.append("</tr>");
        }
        return b.append("</table>").toString();
    }

    private static String fact(Situation.Fact fact) {
        // The priority stands out: its label near black, the chosen priority in green (Gál Timea, 2026-12-05).
        if (fact.label().equals("PRIORITY")) {
            return "<td class=\"fact\"><span class=\"fl dark\">" + esc(fact.label()) + "</span><span class=\"prio\">"
                    + esc(fact.value()) + "</span></td>";
        }
        return "<td class=\"fact\"><span class=\"fl\">" + esc(fact.label()) + "</span>" + esc(fact.value()) + "</td>";
    }

    // ------------------------------------------------------------------ resources at the address

    private String resourceTable() {
        StringBuilder b = new StringBuilder("<table class=\"data\"><thead><tr>")
                .append("<th>Resource</th><th>Value at this place</th><th>Source</th><th>Confidence</th>")
                .append("<th>Result</th></tr></thead><tbody>");
        for (Resources.Row r : resources) {
            String css = switch (r.result()) {
                case AVAILABLE, GOOD -> "ok";
                case POSSIBLE -> "maybe";
                case RULED_OUT -> "bad";
                case NOT_ASSESSED, NO_DATA -> "grey";
            };
            b.append("<tr><td><b>").append(esc(resourceName(r.kind()))).append("</b></td>")
                    .append("<td>").append(esc(r.value())).append("</td>")
                    .append("<td class=\"src\">").append(esc(r.source())).append("</td>")
                    .append("<td>").append(esc(confidence(r.confidence()))).append("</td>")
                    .append("<td class=\"res\"><span class=\"").append(css).append("\">").append(esc(r.result().label))
                    .append("</span>");
            if (r.why() != null) b.append("<br/><span class=\"why\">").append(esc(r.why())).append("</span>");
            b.append("</td></tr>");
        }
        return b.append("</tbody></table>").toString();
    }

    static String resourceName(Resources.Kind k) {
        return switch (k) {
            case SOLAR -> "Solar";
            case WIND -> "Wind";
            case HYDRO -> "Hydro";
            case BIOMASS -> "Biomass";
            case GEOTHERMAL -> "Geothermal";
        };
    }

    private static String confidence(Resources.Confidence c) {
        return switch (c) {
            case HIGH -> "High";
            case MEDIUM -> "Medium";
            case LOW -> "Low";
        };
    }

    /** How each value was found and judged, so the reader sees how carefully it was done. */
    List<String> resourceNotes() {
        List<String> out = new ArrayList<>();
        out.add(esc("Solar: PVGIS 5.3 of the European Commission’s Joint Research Centre, from satellite measurements, "
                + "for 1 kWp of panels with 14% system losses. Your roof’s direction is counted with the expert’s factors: "
                + "facing the equator 100%, east or west 75–85%, flat 85–88%, away from the equator 40–55%. "
                + "Confidence high: satellite yields are within about 5% of measured ones."));
        out.add(esc("Wind: Global Wind Atlas 4.0 (DTU, World Bank Group), the long-term mean. Taken down to a "
                + f.roundLength(Resources.TOWER_M) + " tower by the usual height law and the expert’s factor for the "
                + "surroundings (wide open 1.00, some trees or buildings 0.89, lots 0.65). Limits: below "
                + f.speed(Wind.POSSIBLE_MS) + " ruled out, up to " + f.speed(Wind.GOOD_MS) + " possible, above it good. "
                + "A turbine also needs a free spot on the plot " + f.roundLength(OtherOptions.WIND_SETBACK_M) + " from every side "
                + "(or about " + f.area(Wind.MIN_LAND_M2) + " of open land without a drawn plot), checked with the options. "
                + "Confidence medium: trees and buildings close by change the wind a lot."));
        out.add(esc("Hydro: RiverATLAS (HydroSHEDS), the nearest river reach and its monthly flows; "
                + f.whole(HydroData.ECOLOGICAL_SHARE * 100) + "% of the flow stays in the river for nature. "
                + "Limits (expert): within " + f.roundLength(Hydro.MAX_STREAM_DISTANCE_M) + " of the home, a pipe of at most "
                + f.roundLength(Hydro.MAX_PIPE_M) + ", at least " + f.roundLength(Hydro.MIN_HEAD_M) + " of drop, "
                + f.whole(Hydro.MIN_FLOW_LPS) + " L/s in the driest month and " + f.whole(Hydro.MIN_POWER_W) + " W. "
                + "Confidence medium: small streams are often missing, and the drop along a reach is an average."));
        out.add(esc("Biomass: biogas from your own answers, with the manure of each animal from the expert’s table; a "
                + "digester needs at least " + f.mass(Eligibility.MIN_MANURE_KG_PER_DAY) + " a day. The residues around "
                + "you (MapSPAM 2020, IFPRI; ESA CCI Biomass) show the local supply of wood and pellets, for information "
                + "(confidence medium)."));
        out.add(esc("Geothermal: SoilTemp (Lembrechts et al. 2022), the mean soil temperature near the surface, which a "
                + "ground-source heat pump draws on; the temperature deeper down from the Global Heat Flow Database 2024 "
                + "(IHFC), for information. Confidence medium; deeper down low where measurements are far away."));
        return out;
    }

    // ------------------------------------------------------------------ the baseline

    private String baselineTable() {
        StringBuilder b = new StringBuilder("<table class=\"data\"><thead><tr>")
                .append("<th>Energy</th><th>Use a year</th><th>Your price</th>")
                .append("<th class=\"r\">Cost a year</th><th class=\"r\">CO₂ a year</th></tr></thead><tbody>");
        for (Line l : baseline.lines()) {
            b.append("<tr><td>").append(esc(name(l.energy()))).append("</td>")
                    .append("<td>").append(esc(use(l))).append("</td>")
                    .append("<td>").append(esc(priceText(l))).append("</td>")
                    .append("<td class=\"r\">").append(esc(f.money(l.costYear()))).append("</td>")
                    .append("<td class=\"r\">").append(esc(co2(l.co2Kg()))).append("</td></tr>");
        }
        boolean anyKwh = baseline.lines().stream().anyMatch(l -> l.kwhYear() != null);
        b.append("<tr class=\"total\"><td>Total</td><td>")
                .append(anyKwh ? esc("≈ " + f.whole(baseline.kwhYear().typical()) + NBSP + "kWh") : "")
                .append("</td><td></td><td class=\"r\">").append(esc(f.money(baseline.costYear())))
                .append("</td><td class=\"r\">").append(esc(co2(baseline.co2Kg()))).append("</td></tr>");
        return b.append("</tbody></table>").toString();
    }

    static String name(Energy e) {
        return switch (e) {
            case ELECTRICITY -> "Electricity";
            case GAS -> "Piped gas";
            case DISTRICT_HEAT -> "District heating";
            case FIREWOOD -> "Firewood";
            case PELLETS -> "Pellets";
            case GAS_BOTTLES -> "Gas bottles";
            case GENERATOR -> "Generator fuel";
        };
    }

    /** "4,675 kWh", "1,479 m³ ≈ 16,265 kWh", "Not on your bill". */
    private String use(Line l) {
        if (l.energy() == Energy.DISTRICT_HEAT && l.kwhYear() == null) return "Not on your bill";
        if (l.energy() == Energy.GENERATOR) {
            if (!"litre".equals(l.amountUnit())) return "Not known (the money spent only)";
            double v = f.us() ? l.amountYear() / Baseline.LITRES_PER_GALLON : l.amountYear();
            String fuel = amount(v) + NBSP + (f.us() ? "gal" : "l") + " of fuel";
            if (l.kwhYear() == null) return fuel;
            // The electricity it gives out, as a range, and the energy in the fuel (KAN-216, Gál Timea, 2026-12-19).
            GeneratorFuel.Kind kind = Baseline.generatorKind(a);
            double inFuel = l.amountYear() * GeneratorFuel.fuelKwhPerLitre(kind == null ? GeneratorFuel.Kind.PETROL : kind);
            return fuel + " ≈ " + f.whole(l.kwhYear().typical()) + NBSP + "kWh of electricity ("
                    + f.whole(l.kwhYear().low()) + "–" + f.whole(l.kwhYear().high()) + "); " + f.whole(inFuel) + NBSP
                    + "kWh in the fuel";
        }
        String kwh = l.kwhYear() == null ? "" : f.whole(l.kwhYear().typical()) + NBSP + "kWh";
        if (l.energy() == Energy.ELECTRICITY || "kwh".equals(l.amountUnit())) return kwh;
        return amount(l.amountYear()) + NBSP + unit(l) + " ≈ " + kwh;
    }

    /** The unit the person gave the amount in. */
    private String unit(Line l) {
        boolean one = Math.abs(l.amountYear() - 1) < 1e-9;
        return switch (l.energy()) {
            case GAS -> switch (l.amountUnit()) {
                case "m3" -> "m³";
                case "mj" -> "MJ";
                case "therm" -> one ? "therm" : "therms";
                case "ccf" -> "ccf";
                default -> "kWh";
            };
            case DISTRICT_HEAT -> switch (l.amountUnit()) {
                case "mwh" -> "MWh";
                case "gj" -> "GJ";
                case "gcal" -> "Gcal";
                default -> "kWh";
            };
            case FIREWOOD -> switch (l.amountUnit()) {
                case "stacked" -> "m³ stacked";
                case "loose" -> "m³ loose";
                case "solid" -> "m³ solid";
                case "quintal" -> "× 100" + NBSP + "kg";
                case "tonne" -> "t";
                case "cord" -> one ? "cord" : "cords";
                default -> l.amountUnit();
            };
            case PELLETS -> switch (l.amountUnit()) {
                case "kg" -> "kg";
                case "tonne" -> "t";
                case "shortTon" -> one ? "short ton" : "short tons";
                default -> (one ? "bag" : "bags") + " of " + bagSize();
            };
            case GAS_BOTTLES -> (one ? "bottle" : "bottles") + " of " + bottleSize();
            case ELECTRICITY -> "kWh";
            case GENERATOR -> "litre".equals(l.amountUnit()) ? (f.us() ? "gal" : "l") : one ? "month" : "months";
        };
    }

    private String bagSize() {
        JsonNode kg = a.get("pelletBagKg");
        if (kg != null && kg.isNumber()) {
            return f.us() ? amount(kg.asDouble() / 0.45359237) + NBSP + "lb" : amount(kg.asDouble()) + NBSP + "kg";
        }
        return f.us() ? "40" + NBSP + "lb" : "15" + NBSP + "kg";
    }

    private String bottleSize() {
        JsonNode size = a.get("bottleSize");
        String s = size != null && size.isNumber() ? amount(size.asDouble()) : "?";
        String unit = text("bottleUnit", f.us() ? "lb" : "kg");
        return s + NBSP + switch (unit) {
            case "litre" -> "gas".equals(text("bottleLitres", "bottle")) ? "L of liquid gas" : "L";
            case "gallon" -> "gal";
            case "lb" -> "lb";
            default -> "kg";
        };
    }

    /** "1.35 RON/kWh"; for an amount in its own unit also that price: "3.35 RON/m³ (0.305 RON/kWh)". */
    private String priceText(Line l) {
        if (l.pricePerKwh() == null) {
            if (l.energy() == Energy.GENERATOR) {
                String month = f.money(num("generatorFuelPerMonth")) + " a month";
                if (!"litre".equals(l.amountUnit()) || !(l.amountYear() > 0)) return month;
                double perLitre = l.costYear() / l.amountYear();
                return month + " (" + (f.us() ? f.unitPrice(perLitre * Baseline.LITRES_PER_GALLON) + "/gal"
                        : f.unitPrice(perLitre) + "/l") + ")";
            }
            return l.energy() == Energy.DISTRICT_HEAT ? f.money(num("districtPerMonth")) + " a month" : "–";
        }
        String perKwh = f.price(l.pricePerKwh()) + "/kWh";
        if (l.energy() == Energy.GENERATOR) {
            double perLitre = l.costYear() / l.amountYear();
            return (f.us() ? f.unitPrice(perLitre * Baseline.LITRES_PER_GALLON) + "/gal" : f.unitPrice(perLitre) + "/l")
                    + " (" + perKwh + " of electricity)";
        }
        if (l.energy() == Energy.ELECTRICITY || "kwh".equals(l.amountUnit()) || !(l.amountYear() > 0)) return perKwh;
        String perUnit = switch (l.energy()) {
            case GAS -> "/" + unit(new Line(l.energy(), 1, l.amountUnit(), null, 0, null, null));
            case FIREWOOD, PELLETS, DISTRICT_HEAT -> " per " + unit(new Line(l.energy(), 1, l.amountUnit(), null, 0, null, null));
            default -> " per bottle";
        };
        return f.unitPrice(l.costYear() / l.amountYear()) + perUnit + " (" + perKwh + ")";
    }

    private String co2(Range kg) {
        if (kg == null) return "–";
        return f.mass(kg.typical());
    }

    private String amount(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9 || v >= 100) return f.whole(v);
        return f.number(v, 1);
    }

    // ------------------------------------------------------------------ how it was worked out

    List<String> notes() {
        List<String> out = new ArrayList<>();
        Set<String> flags = baseline.flags();
        boolean elec = has(Energy.ELECTRICITY);
        boolean gas = has(Energy.GAS);
        boolean elecMonths = elec && !bool("useYear") && !bool("useAverage");
        boolean gasMonths = gas && !bool("gasUseYear");

        // Where the year comes from.
        List<String> from = new ArrayList<>();
        if (elec && bool("useYear")) from.add("Electricity is your yearly total.");
        if (elec && !bool("useYear") && bool("useAverage")) from.add("Electricity is your average month × 12.");
        if (gas && bool("gasUseYear")) from.add("Gas is your yearly total.");
        if (elecMonths || gasMonths) {
            String what = elecMonths && gasMonths ? "Electricity and gas are" : elecMonths ? "Electricity is" : "Gas is";
            String sentence = what + " from your bills for " + months() + ". ";
            if (flags.contains(Baseline.NO_CLIMATE) || hdd == null) {
                sentence += "The climate of this place was not available, so the three months were taken × 4: "
                        + "check this figure against a year of bills.";
            } else {
                sentence += "Three months become a year by their season and the climate here: " + climate() + ".";
            }
            from.add(sentence);
        }
        if (!from.isEmpty()) out.add(esc(String.join(" ", from)));

        if (elecMonths && hdd != null) {
            out.add(esc("Electricity: 80% of it is taken as the same every month (lights, appliances, cooking), "
                    + "10% as following the heating need and 10% the cooling need, where the climate has them."));
        }
        if (gasMonths && hdd != null) {
            Set<String> uses = texts("uses");
            boolean heating = uses.contains("heating");
            boolean hotWater = uses.contains("hotWater");
            if (flags.contains(Baseline.HEATING_FROM_BUILDING)) {
                out.add(esc("Your gas bills are from months with almost no heating, so they show the hot water and "
                        + "cooking (taken the same every month). The heating is estimated from the building instead: "
                        + "its floor area, age and windows, through a gas boiler. A floor over an unheated basement loses a "
                        + "little less heat than one on the ground (TABULA, with the German factor 0.6); a heated basement "
                        + "counts at 0.6 of its area, as it loses heat to the ground, and a heated attic in full. A winter "
                        + "bill would make it more exact."));
            } else if (heating && hotWater) {
                out.add(esc("Gas: " + f.whole(YearFromMonths.GAS_HOT_WATER_SHARE * 100) + "% of it is taken as hot "
                        + "water and cooking, the same every month, and the rest as heating, following the heating need."));
            } else if (heating) {
                out.add(esc("Gas: all of it is taken as heating, following the heating need."));
            } else {
                out.add(esc("Gas: the same every month, as it does not heat the home."));
            }
        }
        if (has(Energy.GAS_BOTTLES) && hdd != null) {
            out.add(esc("Gas bottles: a summer month’s count every month, and the extra of a winter month spread over "
                    + "the year by the heating need, the coldest month getting all of it."));
        }
        if (has(Energy.DISTRICT_HEAT)) {
            boolean wholeYear = bool("districtWholeYear", true);
            String months = wholeYear ? "all year" : hdd == null
                    ? "in the heating season, taken as " + Baseline.HEATING_MONTHS_UNKNOWN + " months"
                    : "in the heating season: " + Baseline.heatingMonths(hdd) + " months here";
            out.add(esc("District heating: your monthly payment " + months + "."));
        }
        if (flags.contains(Baseline.DISTRICT_HEAT_UNKNOWN)) {
            out.add(esc("District heat is not on your bill, so its energy and CO₂ are not known; only its cost counts."));
        }
        if (flags.contains(Baseline.DISTRICT_CO2_ESTIMATE)) {
            Range g = Baseline.DISTRICT_HEAT_G_PER_KWH;
            out.add(esc("District heating CO₂ is a general figure, " + f.whole(g.typical()) + NBSP + "g/kWh (from "
                    + f.whole(g.low()) + " to " + f.whole(g.high()) + " depending on the plant), until we have one "
                    + "for each country."));
        }
        if (has(Energy.FIREWOOD) || has(Energy.PELLETS)) {
            out.add(esc("Firewood and pellets: the amount of a heating season, at the price you gave. Their energy "
                    + "is an average for the kind and the unit."));
        }
        if (flags.contains(Baseline.GENERATOR_NOT_COUNTED)) {
            out.add(esc("The generator’s fuel was not asked, so it is not counted here."));
        }
        if (baseline.lines().stream().anyMatch(l -> l.energy() == Energy.GENERATOR && l.kwhYear() != null)) {
            boolean assumed = flags.contains(Baseline.GENERATOR_FUEL_ASSUMED);
            boolean diesel = !assumed && Baseline.generatorKind(a) == GeneratorFuel.Kind.DIESEL;
            Range r = GeneratorFuel.electricKwhPerLitre(diesel ? GeneratorFuel.Kind.DIESEL : GeneratorFuel.Kind.PETROL);
            out.add(esc("Generator: a small " + (diesel ? "diesel" : "petrol") + " generator turns only part of its "
                    + "fuel into electricity, about " + f.number(r.low(), 1) + "–" + f.number(r.high(), 1) + NBSP
                    + "kWh a litre (from part load to full load, makers’ data; we count "
                    + f.number(r.typical(), 1) + "). That electricity counts in your total."
                    + (assumed ? " We did not know its fuel, so we took petrol." : "")));
        }
        Co2.Electricity e = Co2.electricity(country);
        out.add(esc("CO₂ is the central estimate, in CO₂ equivalent with the supply chain: electricity "
                + (e.known() ? "as generated in your country (Ember, " + e.year() + ")" : "at the world average (Ember)")
                + ", fuels by kind (IPCC 2006, IPCC AR6). Burning wood counts as zero, as in national inventories."));
        return out;
    }

    /** "January, February and March". */
    private String months() {
        JsonNode m = a.get("months");
        List<String> names = new ArrayList<>();
        if (m != null && m.isArray()) m.forEach(v -> names.add(MONTHS[Math.floorMod(v.asInt(), 12)]));
        if (names.isEmpty()) return "three months";
        if (names.size() == 1) return names.get(0);
        return String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
    }

    /** "about 2,539 heating degree days a year, base 15.5 °C, a cool-temperate climate. Climate data: ERA5 …". */
    private String climate() {
        double year = DegreeDays.sum(hdd);
        String days = f.us()
                ? "about " + f.whole(year * 1.8) + " heating degree days (°F) a year, base "
                    + f.number(DegreeDays.HEATING_BASE_C * 1.8 + 32, 1) + NBSP + "°F"
                : "about " + f.whole(year) + " heating degree days a year, base "
                    + f.number(DegreeDays.HEATING_BASE_C, 1) + NBSP + "°C";
        String zone = switch (Baseline.zone(year)) {
            case COLD -> "a cold climate";
            case COOL_TEMPERATE -> "a cool-temperate climate";
            case MILD -> "a mild climate";
            case HOT_HUMID -> "a hot climate with hardly any heating";
            default -> "";
        };
        return days + ", " + zone + ". Climate data: " + ClimateData.source();
    }

    // ------------------------------------------------------------------ prices

    private String priceTable() {
        StringBuilder rows = new StringBuilder();
        for (Line l : baseline.lines()) {
            if (l.pricePerKwh() == null) continue;
            double p = l.pricePerKwh();
            // The generator's price is per kWh of its electricity (KAN-216).
            String label = l.energy() == Energy.GENERATOR ? "Generator electricity" : name(l.energy());
            rows.append("<tr><td>").append(esc(label)).append(" (").append(esc(f.currencySymbol()))
                    .append("/kWh)</td><td class=\"r\">").append(esc(f.significant(p * (1 - PRICE_SPREAD))))
                    .append("</td><td class=\"r\"><b>").append(esc(f.significant(p))).append("</b></td><td class=\"r\">")
                    .append(esc(f.significant(p * (1 + PRICE_SPREAD)))).append("</td><td>")
                    .append(esc(priceSource(l))).append("</td></tr>");
        }
        if (rows.isEmpty()) return "";
        return "<table class=\"data\"><thead><tr><th>Price</th><th class=\"r\">Low</th><th class=\"r\">Central</th>"
                + "<th class=\"r\">High</th><th>From</th></tr></thead><tbody>" + rows + "</tbody></table>";
    }

    private String priceSource(Line l) {
        return switch (l.energy()) {
            case ELECTRICITY -> bool("useYear") ? "Your yearly total" : bool("useAverage") ? "Your average month"
                    : "Your bills (" + months() + ")";
            case GAS -> bool("gasUseYear") ? "Your yearly total" : "Your bills (" + months() + ")";
            case DISTRICT_HEAT -> "Your monthly payment and heat";
            default -> "The price you gave";
        };
    }

    // ------------------------------------------------------------------ reading

    private boolean has(Energy e) {
        return baseline.lines().stream().anyMatch(l -> l.energy() == e);
    }

    private boolean bool(String field) {
        return bool(field, false);
    }

    private boolean bool(String field, boolean otherwise) {
        JsonNode n = a.get(field);
        return n != null && n.isBoolean() ? n.asBoolean() : otherwise;
    }

    private double num(String field) {
        JsonNode n = a.get(field);
        return n != null && n.isNumber() ? n.asDouble() : 0;
    }

    private String text(String field, String otherwise) {
        JsonNode n = a.get(field);
        return n != null && n.isTextual() ? n.asText() : otherwise;
    }

    private Set<String> texts(String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = a.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }
}
