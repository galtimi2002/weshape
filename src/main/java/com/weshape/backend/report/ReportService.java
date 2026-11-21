package com.weshape.backend.report;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weshape.backend.assessment.Assessment;
import com.weshape.backend.assessment.AssessmentRepository;
import com.weshape.backend.climate.ClimateData;
import com.weshape.backend.exception.NotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * The report of a saved assessment. Built step by step with Timi: so far page 2 ("Your situation and
 * energy today"); the other pages follow once each is agreed.
 */
@Service
public class ReportService {

    private final AssessmentRepository repository;
    private final ObjectMapper mapper;
    private final ClimateData climate;

    public ReportService(AssessmentRepository repository, ObjectMapper mapper, ClimateData climate) {
        this.repository = repository;
        this.mapper = mapper;
        this.climate = climate;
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
        return html(a, answers, climate.monthlyMeanC(a.getLatitude(), a.getLongitude()));
    }

    /**
     * @param monthlyMeanC the place's monthly mean temperatures, January first; null when not known
     */
    static String html(Assessment a, JsonNode answers, double[] monthlyMeanC) {
        ReportFormat f = new ReportFormat(a.getCountry(), a.getUnitSystem(), a.getCurrency());
        Baseline.Result baseline = Baseline.of(answers, a.getCountry(), monthlyMeanC);
        String page2 = new SituationPage(answers, a.getCountry(), f, baseline, monthlyMeanC).html();
        ReportHtml.Frame frame = new ReportHtml.Frame(a.getReportNumber(), a.getAddress(), a.getLatitude(),
                a.getLongitude(), a.getMadeOn(), a.getValidUntil());
        return ReportHtml.document(frame, f, List.of(page2));
    }
}
