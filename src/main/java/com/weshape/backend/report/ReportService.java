package com.weshape.backend.report;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weshape.backend.assessment.Assessment;
import com.weshape.backend.assessment.AssessmentRepository;
import com.weshape.backend.climate.ClimateData;
import com.weshape.backend.bio.BioData;
import com.weshape.backend.bio.BioPoint;
import com.weshape.backend.exception.NotFoundException;
import com.weshape.backend.geo.GeoData;
import com.weshape.backend.geo.GeoPoint;
import com.weshape.backend.hydro.HydroData;
import com.weshape.backend.hydro.HydroPoint;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.solar.SolarPoint;
import com.weshape.backend.solar.SolarResource;
import com.weshape.backend.wind.WindData;
import com.weshape.backend.wind.WindPoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The report of a saved assessment. Built step by step with Timi: so far "Your situation and energy
 * today" with the resources at the address, and the rooftop solar page; the others follow once each is agreed.
 */
@Service
public class ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportService.class);

    private final AssessmentRepository repository;
    private final ObjectMapper mapper;
    private final ClimateData climate;
    private final SolarResource solar;
    private final WindData wind;
    private final HydroData hydro;
    private final BioData bio;
    private final GeoData geo;

    public ReportService(AssessmentRepository repository, ObjectMapper mapper, ClimateData climate,
                         SolarResource solar, WindData wind, HydroData hydro, BioData bio, GeoData geo) {
        this.repository = repository;
        this.mapper = mapper;
        this.climate = climate;
        this.solar = solar;
        this.wind = wind;
        this.hydro = hydro;
        this.bio = bio;
        this.geo = geo;
    }

    /** The report of one of the person's own assessments as PDF; someone else's is "not found". */
    public byte[] pdf(UUID userId, String reportNumber) {
        return ReportPdf.render(html(userId, reportNumber));
    }

    /** The same report as the XHTML the PDF is made from. */
    public String html(UUID userId, String reportNumber) {
        Assessment a = repository.findByReportNumberAndUserId(reportNumber, userId)
                .orElseThrow(() -> new NotFoundException("No assessment " + reportNumber));
        JsonNode answers;
        try {
            answers = mapper.readTree(a.getAnswers());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Saved answers are not JSON: " + reportNumber, e);
        }
        double lat = a.getLatitude();
        double lon = a.getLongitude();
        Resources.Found found = found(lat, lon);
        if (texts(answers, "spaces").contains("balcony")) found = found.withUpright(upright(lat, lon, answers));
        return html(a, answers, climate.monthlyMeanC(lat, lon), found);
    }

    /** What the maps have at the place; nothing there, or the data unreadable, is said on the page. */
    Resources.Found found(double lat, double lon) {
        Look<SolarPoint> s = look("solar", () -> solar.at(lat, lon));
        Look<WindPoint> w = look("wind", () -> wind.point(lat, lon));
        Look<HydroPoint> h = look("hydro", () -> hydro.point(lat, lon));
        Look<BioPoint> b = look("biomass", () -> bio.point(lat, lon));
        Look<GeoPoint> g = look("geothermal", () -> geo.point(lat, lon));
        return new Resources.Found(s.value(), s.unavailable(), w.value(), w.unavailable(), h.value(), h.unavailable(),
                b.value(), b.unavailable(), g.value(), g.unavailable());
    }

    /** PVGIS for an upright panel facing each way of the person's balcony; an entry is null when not known. */
    List<SolarPoint> upright(double lat, double lon, JsonNode answers) {
        List<SolarPoint> out = new ArrayList<>();
        for (int aspect : BalconySolar.aspects(answers)) {
            out.add(look("upright solar", () -> solar.upright(lat, lon, aspect)).value());
        }
        return out;
    }

    private static java.util.Set<String> texts(JsonNode node, String field) {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        JsonNode n = node.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }

    private record Look<T>(T value, boolean unavailable) {
    }

    private static <T> Look<T> look(String what, Supplier<T> read) {
        try {
            return new Look<>(read.get(), false);
        } catch (NotFoundException e) {
            return new Look<>(null, false); // nothing of it at this place
        } catch (RuntimeException e) {
            log.warn("Report: {} data unavailable: {}", what, e.toString());
            return new Look<>(null, true);
        }
    }

    /**
     * @param monthlyMeanC the place's monthly mean temperatures, January first; null when not known
     * @param found        what the maps have at the place; null leaves the resource table out
     */
    static String html(Assessment a, JsonNode answers, double[] monthlyMeanC, Resources.Found found) {
        ReportFormat f = new ReportFormat(a.getCountry(), a.getUnitSystem(), a.getCurrency());
        Baseline.Result baseline = Baseline.of(answers, a.getCountry(), monthlyMeanC);
        List<Resources.Row> resources = found == null ? null : Resources.of(answers, f, a.getLatitude(), found);
        String page2 = new SituationPage(answers, a.getCountry(), f, baseline, monthlyMeanC, resources).html();
        List<String> pages = new ArrayList<>(List.of(page2));
        if (found != null) pages.add(rooftopSolar(a, answers, f, baseline, found.solar()));
        String balcony = found == null ? null : balconySolar(a, answers, f, baseline, found.upright());
        if (balcony != null) pages.add(balcony);
        HeatPumpOption.Result heat = HeatPumpOption.of(answers, a.getCountry(), a.getCurrency(), baseline, monthlyMeanC,
                CountryTable.bundled());
        if (heat.status() != HeatPumpOption.Status.NO_HEATING) {
            pages.add(new HeatPumpPage(heat, f, new ReportFormat(a.getCountry(), a.getUnitSystem(), "USD"),
                    CountryTable.bundled()).html());
        }
        BoilerOption.Result boilers = BoilerOption.of(answers, a.getCountry(), a.getCurrency(), baseline, monthlyMeanC,
                CountryTable.bundled());
        if (boilers.status() != BoilerOption.Status.NO_HEATING) {
            pages.add(new BoilerPage(boilers, f, new ReportFormat(a.getCountry(), a.getUnitSystem(), "USD"),
                    CountryTable.bundled()).html());
        }
        if (found != null) {
            SolarWaterHeater.Result water = SolarWaterHeater.of(answers, a.getCountry(), a.getCurrency(), baseline,
                    found.solar() == null ? Double.NaN : found.solar().pvout(), CountryTable.bundled());
            if (water.status() != SolarWaterHeater.Status.NO_HOT_WATER) {
                pages.add(new SolarWaterHeaterPage(water, f, new ReportFormat(a.getCountry(), a.getUnitSystem(), "USD"),
                        CountryTable.bundled()).html());
            }
        }
        OtherOptions.Result other = OtherOptions.of(answers, a.getCountry(), a.getCurrency(), baseline, monthlyMeanC, found,
                CountryTable.bundled());
        pages.add(new OtherOptionsPage(other, f, new ReportFormat(a.getCountry(), a.getUnitSystem(), "USD")).html());
        ReportHtml.Frame frame = new ReportHtml.Frame(a.getReportNumber(), a.getAddress(), a.getLatitude(),
                a.getLongitude(), a.getMadeOn(), a.getValidUntil());
        return ReportHtml.document(frame, f, pages);
    }

    /** The balcony solar page, from the electricity of the baseline and PVGIS for an upright panel; null without a balcony. */
    static String balconySolar(Assessment a, JsonNode answers, ReportFormat f, Baseline.Result baseline,
                               List<SolarPoint> upright) {
        Baseline.Line electricity = baseline.lines().stream().filter(l -> l.energy() == Baseline.Energy.ELECTRICITY)
                .findFirst().orElse(null);
        double kwh = electricity == null ? 0 : electricity.amountYear();
        double price = electricity == null || electricity.pricePerKwh() == null ? 0 : electricity.pricePerKwh();
        double yield = Double.NaN;
        double[] monthly = null;
        if (upright != null && !upright.isEmpty() && upright.stream().allMatch(p -> p != null)) {
            yield = upright.stream().mapToDouble(SolarPoint::pvout).average().orElse(Double.NaN);
            monthly = new double[12];
            for (SolarPoint p : upright) {
                if (p.pvoutMonthly() == null) {
                    monthly = null;
                    break;
                }
                for (int m = 0; m < 12; m++) monthly[m] += p.pvoutMonthly()[m] / upright.size();
            }
        }
        CountryTable table = CountryTable.bundled();
        BalconySolar.Result r = BalconySolar.of(answers, a.getCountry(), a.getCurrency(), kwh, price, yield, monthly, table);
        if (r.status() == BalconySolar.Status.NO_BALCONY) return null; // no page for a balcony not offered
        ReportFormat usd = new ReportFormat(a.getCountry(), a.getUnitSystem(), "USD");
        String name = new java.util.Locale.Builder().setRegion(a.getCountry()).build().getDisplayCountry(java.util.Locale.ENGLISH);
        return new BalconySolarPage(r, f, usd, name, table).html();
    }

    /** The rooftop solar page, from the electricity of the baseline and the sun at the place. */
    static String rooftopSolar(Assessment a, JsonNode answers, ReportFormat f, Baseline.Result baseline, SolarPoint solar) {
        Baseline.Line electricity = baseline.lines().stream().filter(l -> l.energy() == Baseline.Energy.ELECTRICITY)
                .findFirst().orElse(null);
        double kwh = electricity == null ? 0 : electricity.amountYear();
        double price = electricity == null || electricity.pricePerKwh() == null ? 0 : electricity.pricePerKwh();
        double pvout = solar == null ? Double.NaN : solar.pvout();
        CountryTable table = CountryTable.bundled();
        RooftopSolar.Result r = RooftopSolar.of(answers, f, a.getCountry(), a.getCurrency(), a.getLatitude(), kwh, price,
                pvout, table);
        ReportFormat usd = new ReportFormat(a.getCountry(), a.getUnitSystem(), "USD");
        return new RooftopSolarPage(r, f, usd, solar == null ? null : solar.pvoutMonthly(), table).html();
    }
}
