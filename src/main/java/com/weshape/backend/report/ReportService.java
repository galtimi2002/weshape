package com.weshape.backend.report;

import com.weshape.backend.assessment.ReportDates;
import com.weshape.backend.assessment.ReportTier;
import com.weshape.backend.report.store.ReportStore;
import org.springframework.security.access.AccessDeniedException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weshape.backend.assessment.Assessment;
import com.weshape.backend.assessment.AssessmentRepository;
import com.weshape.backend.climate.ClimateData;
import com.weshape.backend.bio.BioData;
import com.weshape.backend.bio.BioPoint;
import com.weshape.backend.calc.Scoring;
import com.weshape.backend.exception.NotFoundException;
import com.weshape.backend.geo.GeoData;
import com.weshape.backend.geo.GeoPoint;
import com.weshape.backend.hydro.HydroData;
import com.weshape.backend.hydro.HydroPoint;
import com.weshape.backend.protect.ProtectedData;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.solar.SolarPoint;
import com.weshape.backend.solar.SolarResource;
import com.weshape.backend.wind.WindData;
import com.weshape.backend.wind.WindPoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The report of a saved assessment. Built step by step with Gál Timea: so far "Your situation and energy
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
    private final ProtectedData protectedAreas;
    private final ReportStore store;

    public ReportService(AssessmentRepository repository, ObjectMapper mapper, ClimateData climate,
                         SolarResource solar, WindData wind, HydroData hydro, BioData bio, GeoData geo,
                         ProtectedData protectedAreas, ReportStore store) {
        this.repository = repository;
        this.mapper = mapper;
        this.climate = climate;
        this.solar = solar;
        this.wind = wind;
        this.hydro = hydro;
        this.bio = bio;
        this.geo = geo;
        this.protectedAreas = protectedAreas;
        this.store = store;
    }

    /**
     * The report of one of the person's own assessments as PDF; someone else's is "not found". Made the first
     * time and kept; after that the kept report is given, not made again (Gál Timea, 2026-12-15).
     */
    public byte[] pdf(UUID userId, String reportNumber) {
        return pdf(userId, reportNumber, null);
    }

    /**
     * @param sentDay the person's own calendar day as the app sends it; the report is dated by it when it is
     *                within a day of today in UTC, otherwise by today in UTC (KAN-345, Gál Timea, 2026-12-19)
     */
    public byte[] pdf(UUID userId, String reportNumber, LocalDate sentDay) {
        Assessment a = owned(userId, reportNumber);
        // Only a report made for this assessment is given back: a file left under the same number (its
        // assessment deleted, the database emptied) is not this one's, and is made again over it.
        if (a.getGeneratedOn() != null) {
            var kept = store.get(reportNumber);
            if (kept.isPresent()) return kept.get();
        }
        stamp(a, ReportDates.madeOn(sentDay, ReportDates.todayUtc()));
        byte[] pdf = ReportPdf.render(html(userId, reportNumber));
        store.put(reportNumber, pdf);
        return pdf;
    }

    /**
     * Makes the report again with today's data and replaces the kept one. Only for the updated report
     * (PREMIUM2); the others are refused (Gál Timea, 2026-12-15).
     */
    public byte[] regenerate(UUID userId, String reportNumber) {
        return regenerate(userId, reportNumber, null);
    }

    /** @param sentDay the person's own calendar day, as for {@link #pdf(UUID, String, LocalDate)} (KAN-345) */
    public byte[] regenerate(UUID userId, String reportNumber, LocalDate sentDay) {
        Assessment a = owned(userId, reportNumber);
        LocalDate today = ReportDates.madeOn(sentDay, ReportDates.todayUtc());
        if (!ReportTier.PREMIUM2.name().equals(a.getTier())) {
            throw new AccessDeniedException("This report cannot be regenerated");
        }
        // After the year of the updated report the kept report can still be downloaded, not regenerated.
        if (a.getRegenerableUntil() == null || today.isAfter(a.getRegenerableUntil())) {
            throw new AccessDeniedException("The year to regenerate this report has ended");
        }
        stamp(a, today);
        byte[] pdf = ReportPdf.render(html(userId, reportNumber));
        store.put(reportNumber, pdf);
        return pdf;
    }

    /**
     * The report is made today: it is valid until the last day of the month before, a year on. The day the
     * answers were given stays as it was (Gál Timea, 2026-12-15).
     */
    private void stamp(Assessment a, LocalDate today) {
        a.setGeneratedOn(today);
        a.setValidUntil(ReportDates.validUntil(today));
        repository.save(a);
    }

    private Assessment owned(UUID userId, String reportNumber) {
        return repository.findByReportNumberAndUserId(reportNumber, userId)
                .orElseThrow(() -> new NotFoundException("No assessment " + reportNumber));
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
        // For the shade on a roof or balcony drawn in the app: how much of the light is diffuse, month by month.
        if (DrawnScene.of(answers) != null) found = found.withDiffuse(look("diffuse light", () -> solar.diffuseShare(lat, lon)).value());
        Look<ProtectedData.Check> protection = look("protected areas", () -> protectedAreas.check(lat, lon, a.getCountry()));
        return html(a, answers, climate.monthlyMeanC(lat, lon), found, protection.value(), protection.unavailable());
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
        return html(a, answers, monthlyMeanC, found, null, false);
    }

    /**
     * @param protectedAreas the protected areas at and near the place; null when not checked
     * @param protectedUnavailable the check was tried but the data could not be read
     */
    static String html(Assessment a, JsonNode answers, double[] monthlyMeanC, Resources.Found found,
                       ProtectedData.Check protectedAreas, boolean protectedUnavailable) {
        ReportFormat f = new ReportFormat(a.getCountry(), a.getUnitSystem(), a.getCurrency());
        Baseline.Result baseline = Baseline.of(answers, a.getCountry(), monthlyMeanC);
        List<Resources.Row> resources = found == null ? null : Resources.of(answers, f, a.getLatitude(), found);
        String page2 = new SituationPage(answers, a.getCountry(), f, baseline, monthlyMeanC, resources).html();
        CountryTable table = CountryTable.bundled();
        ReportFormat usd = new ReportFormat(a.getCountry(), a.getUnitSystem(), "USD");

        // Every option is worked out first; the ranking decides which get a page.
        RooftopSolar.Result roof = found == null ? null : rooftopResult(a, answers, f, baseline, found.solar(), found.diffuse());
        BalconySolar.Result balconyResult = found == null ? null : balconyResult(a, answers, baseline, found.upright(),
                found.diffuse());
        HeatPumpOption.Result heat = HeatPumpOption.of(answers, a.getCountry(), a.getCurrency(), baseline, monthlyMeanC, table);
        BoilerOption.Result boilers = BoilerOption.of(answers, a.getCountry(), a.getCurrency(), baseline, monthlyMeanC, table);
        SolarWaterHeater.Result water = found == null ? null : SolarWaterHeater.of(answers, a.getCountry(), a.getCurrency(),
                baseline, found.solar() == null ? Double.NaN : found.solar().pvout(), table);
        OtherOptions.Result other = OtherOptions.of(answers, a.getCountry(), a.getCurrency(), baseline, monthlyMeanC, found,
                table);
        Scoring scoring = Scoring.bundled();
        Ranking.Options options = new Ranking.Options(roof, balconyResult, water, heat, boilers, other);
        // A water or wind turbine, a borehole or biogas in a protected area is left out of the ranking (Gál Timea, 2026-12-01).
        Protection.Effect protection = Protection.apply(Ranking.of(answers, a.getCurrency(), baseline, options, scoring,
                table), protectedAreas, protectedUnavailable);
        Ranking.Result ranking = protection.ranking();

        // As in the sample report: page 1 the summary, then "Your situation", then how the options were ranked.
        List<String> pages = new ArrayList<>();
        pages.add(new SummaryPage(ranking, options, answers, baseline, f, found, monthlyMeanC).html());
        // These go on under the page before when there is room; each ranked option starts a new page (Gál Timea,
        // 2026-12-05).
        pages.add(ReportHtml.FLOW + page2);
        pages.add(ReportHtml.FLOW + new RankingPage(ranking, scoring, f, table).html() + protection.rankingNote());
        // Then a page for each ranked option only, numbered as in the ranked options table, best first (Gál Timea,
        // 2026-11-22); options that do not suit the home are named with the reason on page 1, without a page.
        String country = new java.util.Locale.Builder().setRegion(a.getCountry()).build().getDisplayCountry(java.util.Locale.ENGLISH);
        pages.addAll(OptionPages.of(ranking, f, usd, table, roof, found == null || found.solar() == null ? null
                : found.solar().pvoutMonthly(), balconyResult, country, water, heat, boilers, other,
                Baseline.generatorCounted(baseline)));
        // Charging the car, pumping water and cooking ticked as new: what is known so far (Gál Timea, 2026-12-05;
        // cooking KAN-340, 2026-12-20).
        String newUses = new NewUsesPage(answers, f).html();
        if (newUses != null) pages.add(ReportHtml.FLOW + newUses);
        // No sensitivity page any more (Gál Timea, 2026-12-05).
        // What was left out, or is close to, a protected area, and the drilling note.
        String protectedPage = protection.page();
        if (protectedPage != null) pages.add(ReportHtml.FLOW + protectedPage);
        // The last two pages; the red notice only on the very last one (Gál Timea, 2026-11-22).
        ClosingPages closing = new ClosingPages(f, a.getCountry(), a.getCurrency(), table, new ClosingPages.Dates(
                a.getStartedOn(), a.getMadeOn(), a.getValidUntil(),
                // The day it was worked out: the day it was dated by (KAN-345), not the UTC day.
                a.getGeneratedOn() != null ? a.getGeneratedOn() : com.weshape.backend.assessment.ReportDates.todayUtc()));
        pages.add(ReportHtml.FLOW + closing.assumptions());
        pages.add(ReportHtml.FLOW + closing.about(ReportHtml.LOGO));
        ReportHtml.Frame frame = new ReportHtml.Frame(a.getReportNumber(), a.getAddress(), a.getLatitude(),
                a.getLongitude(), a.getGeneratedOn() != null ? a.getGeneratedOn() : a.getMadeOn(), a.getValidUntil());
        return ReportHtml.document(frame, f, pages);
    }

    /** Balcony solar, from the electricity of the baseline and PVGIS for an upright panel. */
    static BalconySolar.Result balconyResult(Assessment a, JsonNode answers, Baseline.Result baseline,
                                             List<SolarPoint> upright) {
        return balconyResult(a, answers, baseline, upright, null);
    }

    static BalconySolar.Result balconyResult(Assessment a, JsonNode answers, Baseline.Result baseline,
                                             List<SolarPoint> upright, double[] diffuse) {
        // Mains and generator electricity together (Gál Timea, 2026-12-19).
        Baseline.HomeElectricity electricity = Baseline.homeElectricity(baseline);
        // Cooking ticked as new comes on top (KAN-340, Gál Timea, 2026-12-20).
        double kwh = electricity.kwh() + OtherOptions.newCookingKwh(answers, a.getCountry());
        double price = electricity.pricePerKwh() == null ? 0 : electricity.pricePerKwh();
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
        return BalconySolar.of(answers, a.getCountry(), a.getCurrency(), kwh, price, yield, monthly, table, diffuse);
    }

    /** Rooftop solar, from the electricity of the baseline and the sun at the place. */
    static RooftopSolar.Result rooftopResult(Assessment a, JsonNode answers, ReportFormat f, Baseline.Result baseline,
                                             SolarPoint solar) {
        return rooftopResult(a, answers, f, baseline, solar, null);
    }

    static RooftopSolar.Result rooftopResult(Assessment a, JsonNode answers, ReportFormat f, Baseline.Result baseline,
                                             SolarPoint solar, double[] diffuse) {
        // Mains and generator electricity together (Gál Timea, 2026-12-19).
        Baseline.HomeElectricity electricity = Baseline.homeElectricity(baseline);
        // Cooking ticked as new comes on top (KAN-340, Gál Timea, 2026-12-20).
        double kwh = electricity.kwh() + OtherOptions.newCookingKwh(answers, a.getCountry());
        double price = electricity.pricePerKwh() == null ? 0 : electricity.pricePerKwh();
        double pvout = solar == null ? Double.NaN : solar.pvout();
        return RooftopSolar.of(answers, f, a.getCountry(), a.getCurrency(), a.getLatitude(), kwh, price, pvout,
                CountryTable.bundled(), diffuse, solar == null ? null : solar.pvoutMonthly());
    }
}
