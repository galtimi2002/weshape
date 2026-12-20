package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Biogas;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.DegreeDays;
import com.weshape.backend.calc.Eligibility;
import com.weshape.backend.calc.HeatDemand;
import com.weshape.backend.calc.Household;
import com.weshape.backend.calc.Hydro;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.SelfConsumption;
import com.weshape.backend.calc.Shading;
import com.weshape.backend.calc.TurbineSpot;
import com.weshape.backend.calc.Wind;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;
import com.weshape.backend.report.Baseline.Energy;
import com.weshape.backend.report.Baseline.Line;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Small wind, micro-hydro, biogas and clean cooking, decided with Gál Timea on 2026-11-22
 * (docs/decisions/2026-11-22-wind-water-biogas-cooking.md). The resource table ({@link Resources}) already
 * says where wind, water and biogas can apply; these work out what they would give.
 *
 * <ul>
 *   <li><b>Small wind:</b> a 5 kW turbine on a 20 m tower, owners with open land "large, like a field" (or at
 *       least 4,000 m²), where the wind at the hub is good or possible. Energy from the measured capacity
 *       factor of small turbines (2–36%, 17% on average) [expert §5, S17]; the share used at home as measured
 *       for solar without a battery ({@link SelfConsumption}, on the safe side); the left-over is worth 0.
 *       Equipment price our own estimate from cost guides, €700–2,400 per kW with the tower [Judgement, WeShape];
 *       no installation; 20 years.</li>
 *   <li><b>Micro-hydro:</b> where the resource table finds it possible; the power and the year's energy,
 *       and at most what it is worth at the person's electricity price. No price: it depends on the site
 *       (the pipe is 30–50% of the cost) [expert §11].</li>
 *   <li><b>Biogas:</b> from at least 20 kg of manure a day, owners, cooking among the uses. The gas replaces
 *       the cooking gas only (about 200 kWh of gas per person a year [expert §2]), at the person's gas
 *       price (or electricity, for electric cooking); the rest is worth 0. The digester is building work:
 *       its price is coming soon (from partner installers), so no payback yet.</li>
 *   <li><b>Clean cooking:</b> everyone who cooks. Gas: an induction hob and an electric pressure cooker
 *       (150 instead of 200 kWh per person [expert §2]) at the person's prices; firewood where there is
 *       hardly a heating season: an improved stove, LPG or an electric pressure cooker [S34]. No equipment
 *       prices (not researched).</li>
 * </ul>
 */
public final class OtherOptions {

    /** The turbine, kW, and its tower, m [Decided with Gál Timea]. */
    public static final double WIND_KW = 5;
    /** Small wind and biogas: nothing is bought again within the 20 years [expert §11: about 20 years]. */
    public static final int LIFETIME_YEARS = 20;
    /** kWh of electricity per kWh of gas for the same cooking: 150 ÷ 200 [expert §2]. */
    public static final double ELECTRIC_PER_GAS_COOKING = 150.0 / 200.0;

    // ------------------------------------------------------------------ wind

    /**
     * {@code NO_ROOM}: the plot is drawn, but no free spot on it is far enough from its sides; {@code SHELTERED}: there
     * are such spots, but something within 150 m of each is too tall for the tower.
     */
    public enum WindStatus { SHOWN, NOT_OWNER, NO_WIND_DATA, TOO_LITTLE_WIND, NO_LAND, NO_ROOM, SHELTERED }

    /**
     * @param usedKwh  the turbine's electricity used at home (the rest is worth 0)
     * @param saving   first year's saving; null without an electricity price
     */
    /**
     * @param turbine the turbine shown (the 5 kW one when nothing is shown)
     * @param larger  when the 1 kW turbine is shown: why the 5 kW one is not (NO_ROOM or SHELTERED); else null
     */
    public record WindResult(WindStatus status, Resources.Hub hub, Range kwhYear, Range usedKwh, Double elecPrice,
                             Range price, String currency, String region, Range saving, Range paybackYears,
                             Double netCash20, double co2SavedKg, Wind.Turbine turbine, WindStatus larger) {
    }

    // ------------------------------------------------------------------ water

    public enum HydroStatus { SHOWN, NOT_OWNER, NOT_POSSIBLE }

    /** @param worthAtMost the year's energy up to the home's use, at the person's electricity price; null without one */
    public record HydroResult(HydroStatus status, double powerW, double kwhYear, Double worthAtMost) {
    }

    // ------------------------------------------------------------------ biogas

    public enum BiogasStatus { SHOWN, NOT_OWNER, NO_COOKING, NOT_ENOUGH_MANURE }

    /**
     * @param cookingNeedKwh gas the household cooks with a year; null when the number of people is not known
     * @param replaces       what the biogas replaces: piped gas, bottled gas or electricity; null when not known
     * @param saving         first year's saving; null when it cannot be worked out
     */
    public record BiogasResult(BiogasStatus status, double manureKgPerDay, Range m3PerDay, Range kwhYear,
                               Range cookingNeedKwh, Range usedKwh, Energy replaces, Double pricePerKwh, Range price,
                               String currency, String region, Range saving, Range paybackYears, Double netCash20,
                               double co2SavedKg) {
    }

    // ------------------------------------------------------------------ cooking

    public enum CookingStatus { SHOWN, NO_COOKING }

    public enum Today { GAS, FIREWOOD_HOT, OTHER }

    /**
     * @param gasKwh          gas for cooking now, a year; null when the number of people is not known
     * @param electricKwh     electricity for the same cooking on induction
     * @param savingYear      the gas not bought − the electricity; null without both prices or the people
     * @param byHousehold     worked out from how often they cook and how many they are (KAN-340), not a person's value
     */
    public record CookingResult(CookingStatus status, Today today, Range gasKwh, Range electricKwh, Double savingYear,
                                Double co2SavedKg, boolean byHousehold) {
    }

    public record Result(WindResult wind, HydroResult hydro, BiogasResult biogas, CookingResult cooking) {
    }

    private OtherOptions() {
    }

    /**
     * @param monthlyMeanC the place's monthly temperatures; null when not known
     * @param found        what the maps have at the place; null when they were not read
     */
    public static Result of(JsonNode a, String country, String currency, Baseline.Result baseline, double[] monthlyMeanC,
                            Resources.Found found, CountryTable table) {
        String ownership = a.path("ownership").asText("");
        boolean owner = !"rent".equals(ownership) && !"shared".equals(ownership);
        Set<String> uses = texts(a, "uses");
        // Mains and generator electricity together (Gál Timea, 2026-12-19).
        Baseline.HomeElectricity elec = Baseline.homeElectricity(baseline);
        Double elecPrice = elec.pricePerKwh();
        double homeKwh = elec.kwh();
        double gPerKwh = Co2.electricity(country).gPerKwh().typical();
        CountryTable.Income income = table.income(country);
        return new Result(wind(a, owner, found, homeKwh, elecPrice, gPerKwh, country, income, currency, table),
                hydro(a, owner, found, homeKwh, elecPrice),
                biogas(a, owner, uses, baseline, country, income, currency, table, gPerKwh),
                cooking(a, uses, baseline, country, monthlyMeanC, gPerKwh));
    }

    // ------------------------------------------------------------------ wind

    static WindResult wind(JsonNode a, boolean owner, Resources.Found found, double homeKwh, Double elecPrice,
                           double gPerKwh, String country, CountryTable.Income income, String currency, CountryTable table) {
        if (!owner) return emptyWind(WindStatus.NOT_OWNER, null);
        Wind.Turbine big = Wind.FIVE_KW, small = Wind.ONE_KW;
        Resources.Hub hub = Resources.windHub(a, found, big.towerM());
        if (hub == null) return emptyWind(WindStatus.NO_WIND_DATA, null);
        if (hub.verdict() == Wind.Verdict.TOO_LOW) return emptyWind(WindStatus.TOO_LITTLE_WIND, hub);
        Room room = roomOnPlot(a, big);
        if (room == Room.FITS || enoughLand(a)) {
            return shown(big, hub, null, homeKwh, elecPrice, gPerKwh, income, currency, table);
        }
        if (room == null) return emptyWind(WindStatus.NO_LAND, hub);
        WindStatus why = room == Room.SHELTERED ? WindStatus.SHELTERED : WindStatus.NO_ROOM;
        // No place for the 5 kW turbine on the plot drawn: the 1 kW one on its lower tower (Gál Timea, 2026-12-04).
        Resources.Hub smallHub = Resources.windHub(a, found, small.towerM());
        if (smallHub.verdict() != Wind.Verdict.TOO_LOW && roomOnPlot(a, small) == Room.FITS) {
            return shown(small, smallHub, why, homeKwh, elecPrice, gPerKwh, income, currency, table);
        }
        return emptyWind(why, hub);
    }

    private static WindResult shown(Wind.Turbine t, Resources.Hub hub, WindStatus larger, double homeKwh, Double elecPrice,
                                    double gPerKwh, CountryTable.Income income, String currency, CountryTable table) {
        Range kwh = Wind.annualKwh(t.kw());
        Range used = homeKwh > 0 ? SelfConsumption.share(kwh.typical() / homeKwh, 0).times(kwh.typical())
                : Range.exactly(0);
        Band band = windBand(income);
        Range eur = band.price().times(t.kw());
        Optional<Range> local = InstalledPrice.convert(eur, "EUR", currency, table);
        String in = local.isPresent() ? currency : "USD";
        Range price = local.orElseGet(() -> InstalledPrice.convert(eur, "EUR", "USD", table).orElse(eur));
        double co2 = used.typical() * gPerKwh / 1000;
        if (elecPrice == null || elecPrice <= 0) {
            return new WindResult(WindStatus.SHOWN, hub, kwh, used, null, price, in, band.region(), null, null, null, co2,
                    t, larger);
        }
        Range saving = used.times(elecPrice);
        Money m = money(price, saving, local.isPresent());
        return new WindResult(WindStatus.SHOWN, hub, kwh, used, elecPrice, price, in, band.region(), saving, m.payback(),
                m.net(), co2, t, larger);
    }

    /**
     * Open land "large, like a field", or at least the expert's 4,000 m² when the area was typed. From
     * 2026-12-03 the app no longer asks about open land (land elsewhere, marked on the map, is coming
     * soon): the free part of the garden counts the same way (Gál Timea). A garden on a drawn plot is
     * looked at by {@link #roomOnPlot} instead: its m² alone does not say that a turbine fits.
     */
    static boolean enoughLand(JsonNode a) {
        var spaces = texts(a, "spaces");
        boolean plotDrawn = plotDrawn(a);
        for (String space : new String[]{"land", "garden"}) {
            if (!spaces.contains(space) || (plotDrawn && space.equals("garden"))) continue;
            JsonNode size = a.path("sizes").path(space);
            JsonNode m2 = size.get("m2");
            if (m2 != null && m2.isNumber() && m2.asDouble() >= Wind.MIN_LAND_M2) return true;
            if (m2 == null && space.equals("land") && "large".equals(size.path("size").asText(""))) return true;
        }
        return false;
    }

    /** How far the 5 kW turbine stands from every side of the plot, m: 1.5 × its 20 m tower = 30 m [expert, S17]. */
    public static final double WIND_SETBACK_M = Wind.setbackM(Wind.FIVE_KW.towerM());

    /** Whether the turbine has a spot on the plot drawn. */
    enum Room { FITS, NO_ROOM, SHELTERED }

    /**
     * Whether the 5 kW turbine has a spot on the plot drawn (Gál Timea, 2026-12-03/04, the expert's rules [S17]): on the
     * free part of the garden, not on the house, {@link #WIND_SETBACK_M} from every side of the plot, and with nothing
     * taller than {@link Wind#tallestAroundM} (10 m below the top of the tower) within 150 m: the buildings and trees
     * the map shows (with the heights the person gave), what they marked new, and their own building. Null when the
     * app gave no plot with its garden's free part (a block of flats, no garden, an older assessment): then the m²
     * decide.
     */
    static Room roomOnPlot(JsonNode a) {
        return roomOnPlot(a, Wind.FIVE_KW);
    }

    /** As {@link #roomOnPlot(JsonNode)}, for this turbine: 1.5 × its tower from the sides, its tower less 10 m around. */
    static Room roomOnPlot(JsonNode a, Wind.Turbine t) {
        if (!plotDrawn(a)) return null;
        double setback = Wind.setbackM(t.towerM());
        List<double[]> plot = corners(a.path("plot"));
        String free = a.path("gardenFree").asText("");
        if (free.equals("none")) return Room.NO_ROOM;
        List<List<double[]>> parts = null;
        if (free.equals("part")) {
            parts = new ArrayList<>();
            for (JsonNode part : a.path("gardenParts")) parts.add(corners(part));
        }
        List<double[]> house = new ArrayList<>();
        for (JsonNode b : a.path("around")) {
            if (!b.path("main").asBoolean(false)) continue;
            // The map gives the building's outline as [lon, lat].
            for (JsonNode p : b.path("outline")) {
                if (p.isArray() && p.size() >= 2) house.add(new double[]{p.get(1).asDouble(), p.get(0).asDouble()});
            }
        }
        if (TurbineSpot.farthestFromSides(plot, parts, house) < setback) return Room.NO_ROOM;
        TurbineSpot.Check clear = clearOfObstacles(a, t.towerM());
        if (clear == null) return Room.FITS;
        return TurbineSpot.farthestFromSides(plot, parts, house, clear) >= setback ? Room.FITS : Room.SHELTERED;
    }

    /** A garden on a plot drawn in the app, with the free part said. */
    static boolean plotDrawn(JsonNode a) {
        return !a.path("noPlot").asBoolean(false) && texts(a, "spaces").contains("garden")
                && corners(a.path("plot")).size() >= 3 && !a.path("gardenFree").asText("").isEmpty();
    }

    /** Whether nothing within 150 m of a spot is taller than the tower allows; null when nothing around is known. */
    static TurbineSpot.Check clearOfObstacles(JsonNode a, double towerM) {
        DrawnScene scene = DrawnScene.of(a);
        DrawnScene.Local at = DrawnScene.localOf(a);
        if (scene == null || at == null) return null;
        double tallest = Wind.tallestAroundM(towerM);
        List<Shading.Obstacle> tall = new ArrayList<>();
        for (Shading.Obstacle o : scene.obstacles()) {
            if (o.top() > tallest) tall.add(o);
        }
        if (scene.own().top() > tallest) tall.add(scene.own());
        if (tall.isEmpty()) return (lat, lon) -> true;
        return (lat, lon) -> {
            double[] p = at.xy(lat, lon);
            for (Shading.Obstacle o : tall) {
                if (distance(o, p[0], p[1]) <= Wind.CLEARANCE_RADIUS_M) return false;
            }
            return true;
        };
    }

    /** From (x, y) to the obstacle, m: to a block's nearest side (0 inside it), to a tree's crown. */
    static double distance(Shading.Obstacle o, double x, double y) {
        if (o.ring() == null) return Math.max(0, Math.hypot(x - o.cx(), y - o.cy()) - o.radius());
        return TurbineSpot.inside(o.ring(), x, y) ? 0 : TurbineSpot.toSides(o.ring(), x, y);
    }

    /** [latitude, longitude] corners. */
    private static List<double[]> corners(JsonNode list) {
        List<double[]> out = new ArrayList<>();
        for (JsonNode c : list) {
            if (c.isArray() && c.size() >= 2 && c.get(0).isNumber() && c.get(1).isNumber()) {
                out.add(new double[]{c.get(0).asDouble(), c.get(1).asDouble()});
            }
        }
        return out;
    }

    record Band(Range price, String region) {
    }

    /**
     * Equipment per kW, €, the same for every country [Judgement, WeShape, from cost guides, E14]: a 5 kW turbine
     * $2,500–8,000 with its controller and a tower with mounting $1,200–6,000, about €3,500–12,000 together (€700–2,400
     * per kW); no foundation or installation work. The expert's only example is $11,000 for a 1.2 kW rooftop turbine,
     * installed.
     */
    static Band windBand(CountryTable.Income income) {
        return new Band(Range.of(700, 2400), InstalledPrice.EUROPEAN_SHOPS);
    }

    private static WindResult emptyWind(WindStatus s, Resources.Hub hub) {
        return new WindResult(s, hub, null, null, null, null, null, null, null, null, null, 0, Wind.FIVE_KW, null);
    }

    // ------------------------------------------------------------------ water

    static HydroResult hydro(JsonNode a, boolean owner, Resources.Found found, double homeKwh, Double elecPrice) {
        if (!owner) return new HydroResult(HydroStatus.NOT_OWNER, 0, 0, null);
        Hydro.Site site = Resources.hydroSite(a, found);
        if (site == null) return new HydroResult(HydroStatus.NOT_POSSIBLE, 0, 0, null);
        Double worth = elecPrice == null || elecPrice <= 0 || homeKwh <= 0 ? null
                : Math.min(site.annualKwh(), homeKwh) * elecPrice;
        return new HydroResult(HydroStatus.SHOWN, site.powerW(), site.annualKwh(), worth);
    }

    // ------------------------------------------------------------------ biogas

    static BiogasResult biogas(JsonNode a, boolean owner, Set<String> uses, Baseline.Result baseline, String country,
                               CountryTable.Income income, String currency, CountryTable table, double gPerKwh) {
        Map<Biogas.Animal, Integer> animals = Resources.animals(a);
        double manure = Biogas.manureKgPerDay(animals).typical();
        if (!owner) return emptyBiogas(BiogasStatus.NOT_OWNER, manure);
        if (!uses.contains("cooking")) return emptyBiogas(BiogasStatus.NO_COOKING, manure);
        if (!Eligibility.biogasFits(manure)) return emptyBiogas(BiogasStatus.NOT_ENOUGH_MANURE, manure);

        Range m3 = Biogas.manureM3PerDay(animals);
        Range kwh = Biogas.kwhPerYear(m3);
        // A digester is building work, not equipment: its price is coming soon, from partner installers
        // (2026-11-22-equipment-prices.md). The saving is worked out; the price, payback and money are not.
        Range price = null;
        String in = currency;

        int people = a.path("people").asInt(0);
        // By how often they cook and how many they are (KAN-340).
        Range need = people > 0
                ? Household.cookingKwh(region(country), Household.CookingFuel.GAS, people, a.path("cookOften").asText(null))
                : null;
        Line gas = line(baseline, Energy.GAS);
        Line bottles = line(baseline, Energy.GAS_BOTTLES);
        Line elec = line(baseline, Energy.ELECTRICITY);
        Energy replaces = gas != null && gas.pricePerKwh() != null ? Energy.GAS
                : bottles != null && bottles.pricePerKwh() != null ? Energy.GAS_BOTTLES
                : elec != null && elec.pricePerKwh() != null ? Energy.ELECTRICITY : null;
        if (need == null || replaces == null) {
            return new BiogasResult(BiogasStatus.SHOWN, manure, m3, kwh, need, null, replaces, null, price, in,
                    null, null, null, null, 0);
        }
        double used = Math.min(kwh.typical(), need.typical());
        Range usedRange = new Range(Math.min(kwh.low(), need.low()), used, Math.min(kwh.high(), need.high()));
        double perKwh;
        double co2;
        switch (replaces) {
            case GAS -> {
                perKwh = gas.pricePerKwh();
                co2 = used * Co2.perKwh(Co2.Fuel.NATURAL_GAS).typical() / 1000;
            }
            case GAS_BOTTLES -> {
                perKwh = bottles.pricePerKwh();
                co2 = used * Co2.perKwh(Co2.Fuel.LPG).typical() / 1000;
            }
            default -> {
                perKwh = elec.pricePerKwh() * ELECTRIC_PER_GAS_COOKING;
                co2 = used * ELECTRIC_PER_GAS_COOKING * gPerKwh / 1000;
            }
        }
        Range saving = usedRange.times(perKwh);
        return new BiogasResult(BiogasStatus.SHOWN, manure, m3, kwh, need, usedRange, replaces, perKwh, price, in,
                null, saving, null, null, co2);
    }

    private static BiogasResult emptyBiogas(BiogasStatus s, double manure) {
        return new BiogasResult(s, manure, null, null, null, null, null, null, null, null, null, null, null, null, 0);
    }

    // ------------------------------------------------------------------ cooking

    static CookingResult cooking(JsonNode a, Set<String> uses, Baseline.Result baseline, String country,
                                 double[] monthlyMeanC, double gPerKwh) {
        if (!uses.contains("cooking")) return new CookingResult(CookingStatus.NO_COOKING, Today.OTHER, null, null, null, null, false);
        // What the cooking runs on, as the person said it (Powers); before that was asked, any gas or wood.
        Set<String> sources = Powers.known(a) ? Powers.of(a, "cooking") : texts(a, "sources");
        boolean gasNow = sources.contains("pipedGas") || sources.contains("gasBottles");
        boolean hot = false;
        if (monthlyMeanC != null) {
            HeatDemand.Zone zone = Baseline.zone(DegreeDays.sum(DegreeDays.heating(monthlyMeanC)));
            hot = zone == HeatDemand.Zone.HOT_HUMID || zone == HeatDemand.Zone.HOT_ARID;
        }
        Today today = gasNow ? Today.GAS : sources.contains("wood") && hot ? Today.FIREWOOD_HOT : Today.OTHER;
        if (today != Today.GAS) return new CookingResult(CookingStatus.SHOWN, today, null, null, null, null, false);
        int people = a.path("people").asInt(0);
        if (people <= 0) return new CookingResult(CookingStatus.SHOWN, today, null, null, null, null, false);
        Household.Region region = region(country);
        // By how often they cook and how many they are (KAN-340, Gál Timea, 2026-12-20).
        String often = a.path("cookOften").asText(null);
        Range gasKwh = Household.cookingKwh(region, Household.CookingFuel.GAS, people, often);
        Range elecKwh = Household.cookingKwh(region, Household.CookingFuel.ELECTRIC, people, often);
        Line gas = sources.contains("pipedGas") ? line(baseline, Energy.GAS) : line(baseline, Energy.GAS_BOTTLES);
        Line elec = line(baseline, Energy.ELECTRICITY);
        Co2.Fuel fuel = sources.contains("pipedGas") ? Co2.Fuel.NATURAL_GAS : Co2.Fuel.LPG;
        double co2 = gasKwh.typical() * Co2.perKwh(fuel).typical() / 1000 - elecKwh.typical() * gPerKwh / 1000;
        Double saving = gas == null || gas.pricePerKwh() == null || elec == null || elec.pricePerKwh() == null ? null
                : gasKwh.typical() * gas.pricePerKwh() - elecKwh.typical() * elec.pricePerKwh();
        boolean byHousehold = region == Household.Region.EUROPE
                && ("rarely".equals(often) || "once".equals(often) || "more".equals(often));
        return new CookingResult(CookingStatus.SHOWN, today, gasKwh, elecKwh, saving, co2, byHousehold);
    }

    /**
     * Electricity a year for cooking ticked as a new use (nothing cooks today; KAN-340, Gál Timea, 2026-12-20):
     * added to the electricity the solar options are sized for. 0 when cooking is not new or the number of
     * people is not known.
     */
    static double newCookingKwh(JsonNode a, String country) {
        boolean cooking = false;
        for (JsonNode u : a.path("uses")) cooking |= "cooking".equals(u.asText());
        if (!cooking || !Powers.known(a) || !Powers.of(a, "cooking").isEmpty()) return 0;
        int people = a.path("people").asInt(0);
        if (people <= 0) return 0;
        return Household.cookingKwh(region(country), Household.CookingFuel.ELECTRIC, people,
                a.path("cookOften").asText(null)).typical();
    }

    // ------------------------------------------------------------------ shared

    /** The expert's cooking regions: Europe, the USA and Canada, everywhere else as Africa and Latin America. */
    static Household.Region region(String country) {
        String c = country == null ? "" : country.toUpperCase(Locale.ROOT);
        if (InstalledPrice.isCentralEasternEurope(c) || InstalledPrice.isWesternEurope(c)) return Household.Region.EUROPE;
        if (c.equals("US") || c.equals("CA")) return Household.Region.USA;
        return Household.Region.AFRICA_LATAM;
    }

    record Money(Range payback, Double net) {
    }

    /** Payback and the cash after 20 years, nothing bought again; none when the price is not in the person's currency. */
    static Money money(Range price, Range saving, boolean inPersonsCurrency) {
        if (!inPersonsCurrency) return new Money(null, null);
        Range simple = saving.low() > 0 ? Payback.simple(price, saving) : null;
        Double typ = saving.typical() > 0 ? Payback.years(price.typical(), saving.typical(), 0, 0, 0) : null;
        Range payback = null;
        if (typ != null) {
            Double lo = simple == null ? typ : Payback.years(simple.low() * saving.typical(), saving.typical(), 0, 0, 0);
            Double hi = simple == null ? null : Payback.years(simple.high() * saving.typical(), saving.typical(), 0, 0, 0);
            payback = new Range(Math.min(lo == null ? typ : lo, typ), typ, hi == null ? Payback.YEARS : Math.max(hi, typ));
        }
        return new Money(payback, Payback.netCash(price.typical(), saving.typical(), 0, 0, 0));
    }

    private static Line line(Baseline.Result baseline, Energy e) {
        return baseline.lines().stream().filter(l -> l.energy() == e).findFirst().orElse(null);
    }

    private static Set<String> texts(JsonNode a, String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = a.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }
}
