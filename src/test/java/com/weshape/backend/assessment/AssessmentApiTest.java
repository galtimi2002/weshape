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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
                .put("address", "Strada X 29, Cluj-Napoca, Romania").put("tier", "PREMIUM2");
        if (madeOn != null) b.put("madeOn", madeOn.toString()).put("startedOn", madeOn.minusDays(2).toString());
        b.set("answers", answers);
        return MAPPER.writeValueAsString(b);
    }

    /** The report number of the day's [n]th assessment at any time, any initials (other tests may name the person). */
    private static String numberOf(LocalDate day, int n) {
        return "WSE-" + day + "-\\d{2}-\\d{2}-\\d{2}-" + String.format("%05d", n) + "-[A-Z]{2}-RO-PREMIUM";
    }

    @Test
    @DisplayName("the report number takes the person's own time and the country of the place assessed")
    void numberFromLocalTimeAndPlace() throws Exception {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        ObjectNode answers = SampleAnswers.answers();
        ((ObjectNode) answers.get("place")).put("country", "hu");
        ObjectNode b = (ObjectNode) MAPPER.readTree(body(answers, today));
        b.put("madeAt", today + "T13:10:45.123");
        send(ADA, MAPPER.writeValueAsString(b))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportNumber", matchesPattern("WSE-" + today + "-13-10-45-00001-[A-Z]{2}-HU-PREMIUM")));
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
        String first = send(ADA, body(SampleAnswers.answers(), today))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportNumber", matchesPattern(numberOf(today, 1))))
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
        assertThat((String) JsonPath.read(first, "$.reportNumber"))
                .matches("WSE-\\d{4}(-\\d{2}){5}-\\d{5}-[A-Z]{2}-[A-Z]{2}-(FREE|PREMIUM)");

        // The next one of the day, even from someone else.
        send(BELA, body(SampleAnswers.answers(), today))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportNumber", matchesPattern(numberOf(today, 2))));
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
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].reportNumber").value(number))
                .andExpect(jsonPath("$.items[0].answers").doesNotExist());

        mockMvc.perform(get("/api/v1/assessments/" + number).header("Authorization", ADA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answers.electricityKwh[0]").value(40))
                .andExpect(jsonPath("$.answers.priority").value("upfront"))
                .andExpect(jsonPath("$.address").value("Strada X 29, Cluj-Napoca, Romania"));

        // Someone else's assessment is not to be found.
        mockMvc.perform(get("/api/v1/assessments/" + number).header("Authorization", BELA))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/assessments").header("Authorization", BELA))
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.total").value(0));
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
                .andExpect(jsonPath("$.reportNumber", matchesPattern(numberOf(today, 1))));
    }

    @Test
    @DisplayName("the report type picked for testing is kept; the number ends in FREE or PREMIUM")
    void reportTypes() throws Exception {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String free = body(SampleAnswers.answers(), today).replace("\"tier\":\"PREMIUM2\"", "\"tier\":\"FREE\"");
        send(ADA, free)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportNumber", matchesPattern(".*-RO-FREE")))
                .andExpect(jsonPath("$.tier").value("FREE"))
                .andExpect(jsonPath("$.regenerable").value(false))
                .andExpect(jsonPath("$.regenerableUntil").doesNotExist());
        String once = body(SampleAnswers.answers(), today).replace("\"tier\":\"PREMIUM2\"", "\"tier\":\"PREMIUM1\"");
        send(ADA, once)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reportNumber", matchesPattern(".*-RO-PREMIUM")))
                .andExpect(jsonPath("$.tier").value("PREMIUM1"))
                .andExpect(jsonPath("$.regenerable").value(false));
        send(ADA, body(SampleAnswers.answers(), today))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tier").value("PREMIUM2"))
                .andExpect(jsonPath("$.regenerable").value(true))
                .andExpect(jsonPath("$.regenerableUntil").value(today.plusYears(1).toString()));

        // The unlimited plan is not built yet; no type at all is a fault in the app.
        String unlimited = body(SampleAnswers.answers(), today).replace("\"tier\":\"PREMIUM2\"", "\"tier\":\"PREMIUM3\"");
        send(ADA, unlimited)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.tier").exists());
        String none = body(SampleAnswers.answers(), today).replace(",\"tier\":\"PREMIUM2\"", "");
        send(ADA, none)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.tier").exists());
        assertThat(repository.count()).isEqualTo(3);
    }

    @Test
    @DisplayName("the owner can name an assessment (at most 60 characters) and take the name away; others cannot")
    void name() throws Exception {
        String number = JsonPath.read(send(ADA, body(SampleAnswers.answers(), null))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.reportNumber");
        String path = "/api/v1/assessments/" + number + "/name";
        mockMvc.perform(put(path).header("Authorization", ADA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  Apa farmja  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Apa farmja"))
                .andExpect(jsonPath("$.reportNumber").value(number));
        mockMvc.perform(put(path).header("Authorization", ADA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + "x".repeat(61) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists());
        mockMvc.perform(put(path).header("Authorization", BELA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Not mine\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put(path).header("Authorization", ADA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\" \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").doesNotExist());
    }

    @Test
    @DisplayName("the list comes 20 at a time; the search looks in the report numbers and names of all of them")
    void pagesAndSearch() throws Exception {
        String first = null;
        for (int i = 0; i < 21; i++) {
            String sent = send(ADA, body(SampleAnswers.answers(), null)).andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            if (i == 0) first = JsonPath.read(sent, "$.reportNumber");
        }
        mockMvc.perform(get("/api/v1/assessments").header("Authorization", ADA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(20))
                .andExpect(jsonPath("$.total").value(21))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.pageSize").value(20));
        // The oldest is alone on the second page.
        mockMvc.perform(get("/api/v1/assessments").param("page", "1").header("Authorization", ADA))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].reportNumber").value(first))
                .andExpect(jsonPath("$.page").value(1));

        mockMvc.perform(put("/api/v1/assessments/" + first + "/name").header("Authorization", ADA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Apa farmja\"}"))
                .andExpect(status().isOk());
        // By name, any case; by a piece of the report number; not someone else's.
        mockMvc.perform(get("/api/v1/assessments").param("q", " FARM ").header("Authorization", ADA))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Apa farmja"));
        String piece = first.substring(first.length() - 20).toLowerCase();
        mockMvc.perform(get("/api/v1/assessments").param("q", piece).header("Authorization", ADA))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].reportNumber").value(first));
        mockMvc.perform(get("/api/v1/assessments").param("q", "farm").header("Authorization", BELA))
                .andExpect(jsonPath("$.total").value(0));
        // A % or _ typed is looked for as it is, not as a wildcard.
        mockMvc.perform(get("/api/v1/assessments").param("q", "%").header("Authorization", ADA))
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/api/v1/assessments").param("q", "WSE_").header("Authorization", ADA))
                .andExpect(jsonPath("$.total").value(0));
    }
}
