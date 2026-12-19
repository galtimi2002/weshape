package com.weshape.backend.report;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jayway.jsonpath.JsonPath;
import com.weshape.backend.assessment.AssessmentRepository;
import com.weshape.backend.assessment.SampleAnswers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Report API")
class ReportApiTest {

    private static final String ADA = "Bearer dev:ada:ada@weshape.energy";
    private static final String BELA = "Bearer dev:bela:bela@weshape.energy";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private AssessmentRepository repository;

    @BeforeEach
    void reset() {
        repository.deleteAll();
    }

    private String submit() throws Exception {
        return submit("PREMIUM2");
    }

    private String submit(String tier) throws Exception {
        ObjectNode b = MAPPER.createObjectNode()
                .put("language", "en").put("country", "RO").put("unitSystem", "METRIC").put("currency", "RON")
                .put("address", "Strada X 29, Cluj-Napoca, Romania").put("tier", tier);
        b.set("answers", SampleAnswers.answers());
        String body = mockMvc.perform(post("/api/v1/assessments").header("Authorization", ADA)
                        .contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsString(b)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.reportNumber");
    }

    @Test
    @DisplayName("the owner gets the PDF; someone else gets 404; without signing in 401")
    void download() throws Exception {
        String number = submit();
        byte[] pdf = mockMvc.perform(get("/api/v1/assessments/" + number + "/report.pdf").header("Authorization", ADA))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", "inline; filename=\"" + number + ".pdf\""))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        String t = ReportPdfTest.text(pdf);
        assertThat(t).contains(number).contains("Your situation and energy today").contains("Back of the roof: there is a chimney");

        mockMvc.perform(get("/api/v1/assessments/" + number + "/report.pdf").header("Authorization", BELA))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/assessments/" + number + "/report.pdf"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("the report is kept once made; only the updated report (PREMIUM2) can be regenerated")
    void keptAndRegenerated() throws Exception {
        String once = submit("PREMIUM1");
        byte[] first = mockMvc.perform(get("/api/v1/assessments/" + once + "/report.pdf").header("Authorization", ADA))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        byte[] again = mockMvc.perform(get("/api/v1/assessments/" + once + "/report.pdf").header("Authorization", ADA))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(again).isEqualTo(first);
        mockMvc.perform(post("/api/v1/assessments/" + once + "/report/regenerate").header("Authorization", ADA))
                .andExpect(status().isForbidden());

        // Opening it the first time makes the report today: valid until the last day of the month before, a year on.
        java.time.LocalDate today = com.weshape.backend.assessment.ReportDates.todayUtc();
        mockMvc.perform(get("/api/v1/assessments/" + once).header("Authorization", ADA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedOn").value(today.toString()))
                .andExpect(jsonPath("$.validUntil").value(com.weshape.backend.assessment.ReportDates.validUntil(today).toString()));

        String updated = submit("PREMIUM2");
        mockMvc.perform(post("/api/v1/assessments/" + updated + "/report/regenerate").header("Authorization", ADA))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
        mockMvc.perform(post("/api/v1/assessments/" + updated + "/report/regenerate").header("Authorization", BELA))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("the report is dated by the person's own day the app sends, within a day of UTC; else by UTC (KAN-345)")
    void datedByTheLocalDay() throws Exception {
        java.time.LocalDate utc = com.weshape.backend.assessment.ReportDates.todayUtc();
        // 00:30 in Romania (UTC+2) is still the day before in UTC: the app's day is used.
        String updated = submit("PREMIUM2");
        java.time.LocalDate local = utc.plusDays(1);
        mockMvc.perform(post("/api/v1/assessments/" + updated + "/report/regenerate").param("today", local.toString())
                        .header("Authorization", ADA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/assessments/" + updated).header("Authorization", ADA))
                .andExpect(jsonPath("$.generatedOn").value(local.toString()))
                .andExpect(jsonPath("$.validUntil").value(com.weshape.backend.assessment.ReportDates.validUntil(local).toString()));

        // A day too far from UTC is not believed.
        String once = submit("PREMIUM1");
        mockMvc.perform(get("/api/v1/assessments/" + once + "/report.pdf").param("today", utc.plusDays(5).toString())
                        .header("Authorization", ADA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/assessments/" + once).header("Authorization", ADA))
                .andExpect(jsonPath("$.generatedOn").value(utc.toString()));
    }
}
