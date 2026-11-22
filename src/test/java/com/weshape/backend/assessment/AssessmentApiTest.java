package com.weshape.backend.assessment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Assessments API")
class AssessmentApiTest {

    private static final String ADA = "Bearer dev:ada:ada@weshape.energy";
    private static final String BELA = "Bearer dev:bela:bela@weshape.energy";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private AssessmentRepository repository;

    @BeforeEach
    void reset() {
        repository.deleteAll();
    }

    private static String body(ObjectNode answers, LocalDate madeOn) throws Exception {
        ObjectNode b = MAPPER.createObjectNode()
                .put("language", "hu").put("country", "RO").put("unitSystem", "METRIC").put("currency", "RON")
                .put("address", "Strada X 29, Cluj-Napoca, Romania");
        if (madeOn != null) b.put("madeOn", madeOn.toString()).put("startedOn", madeOn.minusDays(2).toString());
        b.set("answers", answers);
        return MAPPER.writeValueAsString(b);
    }

    private ResultActions send(String who, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/assessments").header("Authorization", who)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    @DisplayName("needs a signed-in person")
    void needsAuth() throws Exception {
        mockMvc.perform(post("/api/v1/assessments").contentType(MediaType.APPLICATION_JSON)
                        .content(body(SampleAnswers.answers(), null)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("a finished assessment is kept with its report number, dates, language, units and currency")
    void submit() throws Exception {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String prefix = ReportNumbers.prefix(today);
        String first = send(ADA, body(SampleAnswers.answers(), today))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportNumber").value(prefix + "00001"))
                .andExpect(jsonPath("$.madeOn").value(today.toString()))
                .andExpect(jsonPath("$.startedOn").value(today.minusDays(2).toString()))
                .andExpect(jsonPath("$.validUntil").value(ReportDates.validUntil(today).toString()))
                .andExpect(jsonPath("$.language").value("hu"))
                .andExpect(jsonPath("$.country").value("RO"))
                .andExpect(jsonPath("$.unitSystem").value("METRIC"))
                .andExpect(jsonPath("$.currency").value("RON"))
                .andExpect(jsonPath("$.latitude").value(46.7712))
                .andExpect(jsonPath("$.flags.length()").value(0))
                .andExpect(jsonPath("$.answers").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(first, "$.reportNumber")).matches("WSE-\\d{4}-\\d{2}-\\d{5}");

        // The next one in the month, even from someone else.
        send(BELA, body(SampleAnswers.answers(), today))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportNumber").value(prefix + "00002"));
    }

    @Test
    @DisplayName("every assessment is kept; the list is newest first and without the answers")
    void listAndGet() throws Exception {
        send(ADA, body(SampleAnswers.answers(), null)).andExpect(status().isCreated());
        ObjectNode low = SampleAnswers.answers();
        low.set("electricityKwh", MAPPER.createArrayNode().add(40).add(45).add(48));
        String second = send(ADA, body(low, null)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.flags[0]").value(AnswersCheck.LOW_ELECTRICITY))
                .andReturn().getResponse().getContentAsString();
        String number = JsonPath.read(second, "$.reportNumber");

        mockMvc.perform(get("/api/v1/assessments").header("Authorization", ADA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].reportNumber").value(number))
                .andExpect(jsonPath("$[0].answers").doesNotExist());

        mockMvc.perform(get("/api/v1/assessments/" + number).header("Authorization", ADA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answers.electricityKwh[0]").value(40))
                .andExpect(jsonPath("$.answers.priority").value("upfront"))
                .andExpect(jsonPath("$.address").value("Strada X 29, Cluj-Napoca, Romania"));

        // Someone else's assessment is not to be found.
        mockMvc.perform(get("/api/v1/assessments/" + number).header("Authorization", BELA))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/assessments").header("Authorization", BELA))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("an unfinished assessment is refused, naming each fault, and nothing is kept")
    void refused() throws Exception {
        ObjectNode a = SampleAnswers.answers();
        a.remove("priority");
        a.put("gasUnit", "barrel");
        send(ADA, body(a, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['answers.priority']").value("missing"))
                .andExpect(jsonPath("$.fieldErrors['answers.gasUnit']").value("unknown value"));

        String bad = body(SampleAnswers.answers(), null)
                .replace("\"currency\":\"RON\"", "\"currency\":\"XYZ\"")
                .replace("\"language\":\"hu\"", "\"language\":\"klingon\"");
        send(ADA, bad)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.currency").exists())
                .andExpect(jsonPath("$.fieldErrors.language").exists());

        assertThat(repository.count()).isZero();
    }

    @Test
    @DisplayName("a date far from today (a wrong clock) is replaced by today")
    void wrongClock() throws Exception {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        send(ADA, body(SampleAnswers.answers(), today.minusDays(40)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.madeOn").value(today.toString()))
                .andExpect(jsonPath("$.reportNumber", matchesPattern(ReportNumbers.prefix(today) + "\\d{5}")));
    }
}
