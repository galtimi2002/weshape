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
        ObjectNode b = MAPPER.createObjectNode()
                .put("language", "en").put("country", "RO").put("unitSystem", "METRIC").put("currency", "RON")
                .put("address", "Strada X 29, Cluj-Napoca, Romania");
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
                .andExpect(header().string("Content-Disposition", "inline; filename=\"WeShape-Energy-" + number + ".pdf\""))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        String t = ReportPdfTest.text(pdf);
        assertThat(t).contains(number).contains("Your situation and energy today").contains("Back of the roof: there is a chimney");

        mockMvc.perform(get("/api/v1/assessments/" + number + "/report.pdf").header("Authorization", BELA))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/assessments/" + number + "/report.pdf"))
                .andExpect(status().isUnauthorized());
    }
}
