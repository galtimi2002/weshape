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
import com.weshape.backend.solar.SolarPoint;
import com.weshape.backend.solar.SolarResource;
import com.weshape.backend.wind.WindData;
import com.weshape.backend.wind.WindPoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The report of a saved assessment. Built step by step with Timi: so far page 2 ("Your situation and
 * energy today"); the other pages follow once each is agreed.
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
        return html(a, answers, climate.monthlyMeanC(lat, lon), found(lat, lon));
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
        ReportHtml.Frame frame = new ReportHtml.Frame(a.getReportNumber(), a.getAddress(), a.getLatitude(),
                a.getLongitude(), a.getMadeOn(), a.getValidUntil());
        return ReportHtml.document(frame, f, List.of(page2));
    }
}
